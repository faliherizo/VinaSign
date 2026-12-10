import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { CONFIGURATION, LangueService, TraductionService } from '@vinasign/commun';
import { CONTRASTE_MIN, contraste } from './contraste';

/** Marque de l'organisation, rendue par GET /api/v1/branding (VS-123) ; logo PNG en base64. */
export interface VueMarque {
  nomAffiche: string;
  couleurPrimaire: string;
  logo: string | null;
  sousDomaine: string | null;
}

/** Message de chaque refus du serveur, par type de problème (RFC 9457). */
export const MESSAGES_MARQUE: Record<string, string> = {
  'marque-invalide': 'marque.invalide',
  'sous-domaine-pris': 'marque.sousDomainePris',
};

const COULEUR = /^#[0-9a-f]{6}$/;
const SOUS_DOMAINE = /^[a-z0-9](?:[a-z0-9-]{1,38}[a-z0-9])$/;
const LOGO_MAX = 100_000;
const PNG = [0x89, 0x50, 0x4e, 0x47];
const COULEUR_INITIALE = '#1d4ed8';

/** Champ en défaut et la clé du message qui dit quoi corriger. */
type Defauts = Partial<Record<'nom' | 'couleur' | 'logo' | 'sousDomaine', string>>;

/**
 * Écran « Marque » (VS-123) de l'administrateur de l'organisation : nom affiché, couleur des actions, logo et
 * sous-domaine, que voient ses signataires. Le contraste de la couleur avec le texte blanc est calculé et annoncé ; le
 * serveur applique les mêmes règles.
 */
@Component({
  selector: 'app-marque',
  templateUrl: './marque.html',
  styleUrl: './marque.css',
})
export class MarqueOrganisation {
  private readonly http = inject(HttpClient);
  private readonly api = inject(CONFIGURATION).apiUrl + '/api/v1/branding';
  protected readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  protected readonly charge = signal(false);
  protected readonly nom = signal('');
  protected readonly couleur = signal(COULEUR_INITIALE);
  protected readonly logo = signal<string | null>(null);
  protected readonly sousDomaine = signal('');
  protected readonly defauts = signal<Defauts>({});
  protected readonly erreur = signal('');
  protected readonly confirmation = signal('');
  protected readonly envoi = signal(false);
  protected readonly couleurValide = computed(() => COULEUR.test(this.couleur()));
  protected readonly rapport = computed(() => (this.couleurValide() ? contraste(this.couleur(), '#ffffff') : 0));
  protected readonly contrasteSuffisant = computed(() => this.rapport() >= CONTRASTE_MIN);

  constructor() {
    this.http.get<VueMarque>(this.api).subscribe({
      next: (m) => {
        this.nom.set(m.nomAffiche);
        this.couleur.set(m.couleurPrimaire);
        this.logo.set(m.logo);
        this.sousDomaine.set(m.sousDomaine ?? '');
        this.charge.set(true);
      },
      // 404 : aucune marque encore définie, le formulaire part vide.
      error: (e: HttpErrorResponse) => (e.status === 404 ? this.charge.set(true) : this.erreur.set('marque.erreur')),
    });
  }

  /** Rapport affiché à la française ou à l'anglaise, deux décimales. */
  protected rapportAffiche(): string {
    return this.rapport().toLocaleString(this.langues.langue(), { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  }

  protected saisirCouleur(valeur: string): void {
    this.couleur.set(valeur.trim().toLowerCase());
  }

  protected choisirLogo(fichier: File | undefined): void {
    this.defauts.update((d) => ({ ...d, logo: undefined }));
    if (!fichier) {
      return;
    }
    fichier.arrayBuffer().then((octets) => {
      const tete = Array.from(new Uint8Array(octets.slice(0, PNG.length)));
      if (octets.byteLength > LOGO_MAX || tete.join() !== PNG.join()) {
        this.defauts.update((d) => ({ ...d, logo: 'marque.logoInvalide' }));
        return;
      }
      this.logo.set(btoa(String.fromCharCode(...new Uint8Array(octets))));
    });
  }

  protected retirerLogo(): void {
    this.logo.set(null);
  }

  protected enregistrer(): void {
    this.erreur.set('');
    this.confirmation.set('');
    const defauts = this.verifier();
    this.defauts.set(defauts);
    if (Object.keys(defauts).length > 0) {
      this.erreur.set('marque.aCorriger');
      return;
    }
    this.envoi.set(true);
    const corps: VueMarque = { nomAffiche: this.nom().trim(), couleurPrimaire: this.couleur(), logo: this.logo(), sousDomaine: this.sousDomaine().trim() || null };
    this.http.put<VueMarque>(this.api, corps).subscribe({
      next: () => {
        this.envoi.set(false);
        this.confirmation.set('marque.enregistree');
      },
      error: (e: HttpErrorResponse) => {
        this.envoi.set(false);
        const type = String(e.error?.type ?? '').replace(/^.*\//, '');
        this.erreur.set(MESSAGES_MARQUE[type] ?? 'marque.erreurEnregistrement');
      },
    });
  }

  private verifier(): Defauts {
    const d: Defauts = {};
    const nom = this.nom().trim();
    if (nom === '' || nom.length > 80) {
      d.nom = 'marque.nomRequis';
    }
    if (!this.couleurValide()) {
      d.couleur = 'marque.couleurFormat';
    } else if (!this.contrasteSuffisant()) {
      d.couleur = 'marque.contrasteInsuffisant';
    }
    const sousDomaine = this.sousDomaine().trim();
    if (sousDomaine !== '' && !SOUS_DOMAINE.test(sousDomaine)) {
      d.sousDomaine = 'marque.sousDomaineFormat';
    }
    if (this.defauts().logo) {
      d.logo = this.defauts().logo;
    }
    return d;
  }
}
