import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, effect, inject, signal, viewChild } from '@angular/core';
import { CONFIGURATION, LangueService, Referentiel, ReferentielService, TraductionService, ValeurReferentiel } from '@vinasign/commun';
import { forkJoin } from 'rxjs';
import { empreinteGroupee } from '../ancres/ancres';
import { CertificatLu, CertificatRefuse, lireCertificat } from './certificat';

/** Ancre en vigueur ; formes rendues par GET /api/v1/platform/trust-list (VS-190). */
export interface AncreEnVigueur {
  empreinte: string;
  sujet: string;
  fin: string;
}

/** Une version de la liste : opération et motif sont des codes de référentiel. */
export interface ModificationDeListe {
  version: number;
  operation: string;
  empreinte: string;
  motif: string;
  acteur: string;
  le: string;
}

export interface ListeEnVigueur {
  version: number;
  ancres: AncreEnVigueur[];
  historique: ModificationDeListe[];
}

/** Référentiels qui nomment les opérations et les motifs ; l'attribut « operation » d'un motif dit à laquelle il s'applique. */
export const REFERENTIELS_LISTE = { operations: 'operation-liste-confiance', motifs: 'motif-liste-confiance' };

/** Codes des deux opérations du domaine (OperationListe), auxquels le référentiel rattache les motifs. */
export const OPERATIONS = { ajout: 'ajout', retrait: 'retrait' };

/** Message de chaque refus du serveur, par type de problème (RFC 9457). */
export const MESSAGES_LISTE: Record<string, string> = {
  'ancre-deja-presente': 'listeConfiance.dejaPresente',
  'ancre-absente': 'listeConfiance.absente',
  'certificat-non-ancre': 'listeConfiance.nonAncre',
  'motif-inapplicable': 'listeConfiance.motifRequis',
  'liste-modifiee-entre-temps': 'listeConfiance.modifieeEntreTemps',
};

type Defauts = Partial<Record<'certificat' | 'comparee' | 'motif' | 'retrait', string>>;

/**
 * Écran « Liste de confiance » (VS-190) de l'administrateur de la plateforme : les autorités auxquelles VinaSign Verify
 * fait confiance. Une ancre ajoutée rend valides, pour tous, les documents scellés sous elle : l'empreinte est donc
 * calculée dans le navigateur et doit être comparée à celle remise par l'autorité avant que l'ajout soit possible.
 */
@Component({
  selector: 'app-liste-confiance',
  templateUrl: './liste-confiance.html',
  styleUrl: './liste-confiance.css',
})
export class ListeConfiance {
  private readonly http = inject(HttpClient);
  private readonly api = inject(CONFIGURATION).apiUrl + '/api/v1/platform/trust-list';
  private readonly referentiels = inject(ReferentielService);
  private readonly titre = viewChild.required<ElementRef<HTMLElement>>('titre');
  protected readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  protected readonly liste = signal<ListeEnVigueur | null>(null);
  private readonly refs = signal<Record<keyof typeof REFERENTIELS_LISTE, Referentiel> | null>(null);
  protected readonly historique = computed(() => [...(this.liste()?.historique ?? [])].reverse());
  protected readonly motifsAjout = computed(() => this.motifs(OPERATIONS.ajout));
  protected readonly motifsRetrait = computed(() => this.motifs(OPERATIONS.retrait));
  protected readonly certificat = signal<CertificatLu | null>(null);
  protected readonly comparee = signal(false);
  protected readonly motifAjout = signal('');
  /** Empreinte de l'ancre dont le retrait est en cours de saisie ; un seul retrait à la fois. */
  protected readonly aRetirer = signal<string | null>(null);
  protected readonly motifRetrait = signal('');
  protected readonly defauts = signal<Defauts>({});
  protected readonly erreur = signal('');
  protected readonly confirmation = signal('');
  protected readonly envoi = signal(false);
  protected readonly empreinte = empreinteGroupee;

  constructor() {
    effect(() => {
      const langue = this.langues.langue();
      forkJoin({
        operations: this.referentiels.referentiel(REFERENTIELS_LISTE.operations, langue),
        motifs: this.referentiels.referentiel(REFERENTIELS_LISTE.motifs, langue),
      }).subscribe({ next: (r) => this.refs.set(r), error: () => this.erreur.set('listeConfiance.motifsIndisponibles') });
    });
    this.charger();
  }

  private charger(): void {
    this.http.get<ListeEnVigueur>(this.api).subscribe({
      next: (l) => this.liste.set(l),
      error: () => this.erreur.set('listeConfiance.erreur'),
    });
  }

  private motifs(operation: string): readonly ValeurReferentiel[] {
    return this.refs()?.motifs.valeurs.filter((v) => v.attributs['operation'] === operation) ?? [];
  }

  /** Libellé du référentiel dans la langue courante ; à défaut, le code. */
  protected libelle(ref: keyof typeof REFERENTIELS_LISTE, code: string): string {
    return this.refs()?.[ref].valeurs.find((v) => v.code === code)?.libelle ?? code;
  }

  protected date(iso: string): string {
    return new Intl.DateTimeFormat(this.langues.langue(), { dateStyle: 'long' }).format(new Date(iso));
  }

  protected instant(iso: string): string {
    return new Intl.DateTimeFormat(this.langues.langue(), { dateStyle: 'long', timeStyle: 'short' }).format(new Date(iso));
  }

  /** Un autre fichier annule la comparaison déjà déclarée : elle portait sur une autre empreinte. */
  protected async choisir(champ: HTMLInputElement): Promise<void> {
    const fichier = champ.files?.[0];
    this.certificat.set(null);
    this.comparee.set(false);
    this.defauts.set({});
    if (!fichier) {
      return;
    }
    try {
      const lu = await lireCertificat(fichier);
      // Un fichier choisi entre-temps l'emporte sur une lecture plus lente.
      if (champ.files?.[0] === fichier) {
        this.certificat.set(lu);
      }
    } catch (e) {
      this.defauts.set({ certificat: e instanceof CertificatRefuse ? e.cle : 'listeConfiance.certificatIllisible' });
    }
  }

  protected ajouter(champ: HTMLInputElement): void {
    const certificat = this.certificat();
    const defauts: Defauts = {};
    if (certificat === null) {
      defauts.certificat = this.defauts().certificat ?? 'listeConfiance.certificatRequis';
    } else if (!this.comparee()) {
      defauts.comparee = 'listeConfiance.comparaisonRequise';
    }
    if (!this.motifAjout()) {
      defauts.motif = 'listeConfiance.motifRequis';
    }
    if (this.refuser(defauts)) {
      return;
    }
    this.modifier(`${this.api}/anchors`, { certificat: certificat!.pem, motif: this.motifAjout() }, 'listeConfiance.ajoutee', () => {
      champ.value = '';
      this.certificat.set(null);
      this.comparee.set(false);
      this.motifAjout.set('');
    });
  }

  protected basculerRetrait(empreinte: string): void {
    this.aRetirer.update((e) => (e === empreinte ? null : empreinte));
    this.motifRetrait.set('');
    this.defauts.set({});
  }

  protected retirer(empreinte: string): void {
    if (this.refuser(this.motifRetrait() ? {} : { retrait: 'listeConfiance.motifRequis' })) {
      return;
    }
    this.modifier(`${this.api}/anchors/${empreinte}/removal`, { motif: this.motifRetrait() }, 'listeConfiance.retiree',
      () => this.aRetirer.set(null));
  }

  private refuser(defauts: Defauts): boolean {
    this.defauts.set(defauts);
    this.confirmation.set('');
    const refuse = Object.keys(defauts).length > 0;
    this.erreur.set(refuse ? 'listeConfiance.aCorriger' : '');
    return refuse;
  }

  /** Après un succès, le bouton actionné peut avoir disparu : le focus revient au titre, au-dessus de la confirmation. */
  private modifier(adresse: string, corps: object, succes: string, terminer: () => void): void {
    this.envoi.set(true);
    this.http.post<ModificationDeListe>(adresse, corps).subscribe({
      next: () => {
        this.envoi.set(false);
        terminer();
        this.confirmation.set(succes);
        this.charger();
        this.titre().nativeElement.focus();
      },
      error: (e: HttpErrorResponse) => {
        this.envoi.set(false);
        const type = String(e.error?.type ?? '').replace(/^.*\//, '');
        this.erreur.set(MESSAGES_LISTE[type] ?? 'listeConfiance.erreurModification');
        if (e.status === 409 || e.status === 404) {
          this.charger();
        }
      },
    });
  }
}
