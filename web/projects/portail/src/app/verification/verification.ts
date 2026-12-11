import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, computed, effect, inject, signal } from '@angular/core';
import { CONFIGURATION, LangueService, Referentiel, ReferentielService, TraductionService } from '@vinasign/commun';
import { forkJoin } from 'rxjs';

/** Forme rendue par POST /api/v1/verifications (VS-036, VS-190). */
export interface RapportVerification {
  integre: boolean;
  niveau: string;
  surListeDeConfiance: boolean;
  signatures: SignatureVerifiee[];
}

export interface SignatureVerifiee {
  signataire: string;
  valide: boolean;
  horodatage: string | null;
  horodatageDeDocument: boolean;
  ancreDeConfiance: boolean;
  /** ETSI EN 319 102-1 (VS-192) : codes des référentiels indication-validation et sous-indication-validation. */
  indication: string;
  sousIndication: string | null;
}

/** Verdict en langage clair, déduit du rapport : l'ordre des tests fait la gravité. */
/** Référentiels qui donnent leurs libellés aux résultats d'ETSI EN 319 102-1. */
export const REFERENTIELS_VALIDATION = { indications: 'indication-validation', sousIndications: 'sous-indication-validation' };

export type Verdict = 'sans-signature' | 'modifie' | 'hors-liste' | 'valide';

export function verdict(r: RapportVerification): Verdict {
  if (r.signatures.length === 0) {
    return 'sans-signature';
  }
  if (!r.integre) {
    return 'modifie';
  }
  return r.surListeDeConfiance ? 'valide' : 'hors-liste';
}

/**
 * VinaSign Verify (VS-191) : page publique, sans connexion. Le PDF choisi est envoyé tel quel à l'API, qui le vérifie en
 * mémoire et ne le conserve pas. La page ne le garde qu'en mémoire, le temps que le résultat est affiché, pour en demander
 * le rapport PDF : il n'est jamais enregistré par le navigateur et il est oublié dès qu'on vérifie un autre document,
 * qu'on recommence ou qu'on quitte la page. Le verdict en langage clair vient d'abord, le rapport technique est replié.
 */
@Component({
  selector: 'app-verification',
  templateUrl: './verification.html',
  styleUrl: './verification.css',
})
export class Verification {
  private readonly http = inject(HttpClient);
  private readonly configuration = inject(CONFIGURATION);
  private readonly referentiels = inject(ReferentielService);
  protected readonly refs = signal<Record<keyof typeof REFERENTIELS_VALIDATION, Referentiel> | null>(null);
  protected readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  protected readonly rapport = signal<RapportVerification | null>(null);
  protected readonly fichier = signal('');
  protected readonly erreur = signal<string | null>(null);
  protected readonly occupe = signal(false);
  /** Rapport PDF : en préparation, téléchargé, ou motif de l'échec (clé de traduction). */
  protected readonly preparation = signal(false);
  protected readonly telecharge = signal(false);
  protected readonly erreurRapport = signal<string | null>(null);
  /** Le document vérifié, en mémoire seulement, pour en demander le rapport. */
  private document: File | null = null;
  protected readonly verdict = computed(() => {
    const r = this.rapport();
    return r ? verdict(r) : null;
  });
  /** Lus seulement quand un rapport est affiché. */
  protected readonly signatures = computed(() => this.rapport()!.signatures.filter((s) => !s.horodatageDeDocument));
  protected readonly horodatages = computed(() => this.rapport()!.signatures.filter((s) => s.horodatageDeDocument));
  /** Un horodatage de document (PAdES-B-LTA) scelle aussi les données de validation : la preuve est autonome (VS-194). */
  protected readonly autonome = computed(() => this.verdict() === 'valide' && this.horodatages().length > 0);

  constructor() {
    effect(() => {
      const langue = this.langues.langue();
      forkJoin({
        indications: this.referentiels.referentiel(REFERENTIELS_VALIDATION.indications, langue),
        sousIndications: this.referentiels.referentiel(REFERENTIELS_VALIDATION.sousIndications, langue),
      }).subscribe({ next: (refs) => this.refs.set(refs), error: () => this.refs.set(null) });
    });
  }

  /** Libellé d'un code de validation dans la langue choisie ; le code lui-même tant que le référentiel manque. */
  protected libelle(ref: keyof typeof REFERENTIELS_VALIDATION, code: string): string {
    return this.refs()?.[ref].valeurs.find((v) => v.code === code)?.libelle ?? code;
  }

  protected choisir(evenement: Event): void {
    const champ = evenement.target as HTMLInputElement;
    const choisi = champ.files![0];
    if (choisi) {
      this.verifier(choisi);
    }
    champ.value = '';
  }

  protected deposer(evenement: DragEvent): void {
    evenement.preventDefault();
    const depose = evenement.dataTransfer?.files[0];
    if (depose) {
      this.verifier(depose);
    }
  }

  protected survoler(evenement: DragEvent): void {
    evenement.preventDefault();
  }

  verifier(document: File): void {
    this.oublier();
    this.fichier.set(document.name);
    this.occupe.set(true);
    this.http.post<RapportVerification>(`${this.configuration.apiUrl}/api/v1/verifications`, document,
      { headers: { 'Content-Type': 'application/pdf' } }).subscribe({
      next: (r) => { this.document = document; this.rapport.set(r); this.occupe.set(false); },
      error: (e: HttpErrorResponse) => { this.erreur.set(this.motif(e.status, 'verification.erreurService')); this.occupe.set(false); },
    });
  }

  /**
   * Rapport PDF (POST /api/v1/verifications/rapport) du document que l'on vient de vérifier, dans la langue de la page.
   * Le bouton reste focalisable pendant la préparation (aria-disabled) : un second clic est simplement ignoré.
   */
  protected telechargerRapport(): void {
    if (this.preparation()) {
      return;
    }
    this.preparation.set(true);
    this.telecharge.set(false);
    this.erreurRapport.set(null);
    this.http.post(`${this.configuration.apiUrl}/api/v1/verifications/rapport`, this.document,
      { headers: { 'Content-Type': 'application/pdf', Accept: 'application/pdf' }, params: { langue: this.langues.langue() }, responseType: 'blob' })
      .subscribe({
        next: (pdf) => { this.enregistrer(pdf); this.preparation.set(false); this.telecharge.set(true); },
        error: (e: HttpErrorResponse) => { this.erreurRapport.set(this.motif(e.status, 'verification.erreurRapport')); this.preparation.set(false); },
      });
  }

  /** Remet le PDF reçu au navigateur comme un téléchargement ; l'adresse temporaire est libérée aussitôt. */
  private enregistrer(pdf: Blob): void {
    const adresse = URL.createObjectURL(pdf);
    const lien = document.createElement('a');
    lien.href = adresse;
    lien.download = this.i18n.t('verification.nomRapport');
    lien.click();
    URL.revokeObjectURL(adresse);
  }

  protected recommencer(): void {
    this.oublier();
    this.fichier.set('');
  }

  private oublier(): void {
    this.document = null;
    this.rapport.set(null);
    this.erreur.set(null);
    this.telecharge.set(false);
    this.erreurRapport.set(null);
  }

  private motif(statut: number, repli: string): string {
    if (statut === 413) {
      return 'verification.erreurTaille';
    }
    if (statut === 400 || statut === 415 || statut === 422) {
      return 'verification.erreurIllisible';
    }
    return statut === 429 ? 'verification.erreurDebit' : repli;
  }

  /** Date et heure dans la langue choisie, avec le fuseau du lecteur nommé. */
  protected date(iso: string): string {
    return new Intl.DateTimeFormat(this.langues.langue(), { year: 'numeric', month: 'long', day: 'numeric', hour: '2-digit', minute: '2-digit', timeZoneName: 'short' }).format(new Date(iso));
  }

  protected resultat(vrai: boolean): string {
    return this.i18n.t(vrai ? 'verification.oui' : 'verification.non');
  }
}
