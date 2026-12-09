import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, effect, inject, signal } from '@angular/core';
import { CONFIGURATION, LangueService, Referentiel, ReferentielService, TraductionService } from '@vinasign/commun';
import { forkJoin } from 'rxjs';

/** Fournisseur effectif d'une juridiction, rendu par GET /api/v1/trust-providers (VS-157). */
export interface VueFournisseur {
  juridiction: string;
  fournisseur: string;
  choisi: boolean;
}

/** Message de chaque refus du serveur, par type de problème (RFC 9457). */
export const MESSAGES_CHOIX: Record<string, string> = {
  'fournisseur-hors-juridiction': 'fournisseurs.horsJuridiction',
  'fournisseur-non-configure': 'fournisseurs.nonConfigure',
  'fournisseur-confiance-inconnu': 'fournisseurs.inconnu',
};

/** Ce que l'écran affiche, chargé d'un seul tenant : choix effectifs et référentiels qui les nomment. */
interface Donnees {
  choix: VueFournisseur[];
  juridictions: Referentiel;
  fournisseurs: Referentiel;
}

/**
 * Écran « Fournisseur de confiance » (VS-157) de l'administrateur de l'organisation : pour chaque juridiction, le
 * fournisseur qui signe et horodate ses documents. Fournisseurs et juridictions viennent des référentiels ; un
 * fournisseur n'est proposé que pour les juridictions qu'il couvre (attribut « juridictions », vide : toutes).
 */
@Component({
  selector: 'app-fournisseurs-confiance',
  templateUrl: './fournisseurs-confiance.html',
  styleUrl: './fournisseurs-confiance.css',
})
export class FournisseursConfiance {
  private readonly http = inject(HttpClient);
  private readonly api = inject(CONFIGURATION).apiUrl + '/api/v1/trust-providers';
  private readonly referentiels = inject(ReferentielService);
  protected readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  protected readonly donnees = signal<Donnees | null>(null);
  protected readonly selection = signal<Record<string, string>>({});
  protected readonly erreur = signal('');
  protected readonly confirmation = signal('');
  protected readonly envoi = signal(false);

  constructor() {
    effect(() => this.charger(this.langues.langue()));
  }

  private charger(langue: string): void {
    forkJoin({
      choix: this.http.get<VueFournisseur[]>(this.api),
      juridictions: this.referentiels.referentiel('juridiction', langue),
      fournisseurs: this.referentiels.referentiel('fournisseur-confiance', langue),
    }).subscribe({
      next: (d) => {
        this.donnees.set(d);
        this.selection.set(Object.fromEntries(d.choix.map((c) => [c.juridiction, c.fournisseur])));
      },
      error: () => this.erreur.set('fournisseurs.erreur'),
    });
  }

  protected libelle(referentiel: Referentiel, code: string): string {
    return referentiel.valeurs.find((v) => v.code === code)?.libelle ?? code;
  }

  /** Fournisseurs qui couvrent cette juridiction. */
  protected proposes(d: Donnees, juridiction: string) {
    return d.fournisseurs.valeurs.filter((f) => {
      const couvertes = (f.attributs['juridictions'] ?? '').split(' ').filter((c) => c !== '');
      return couvertes.length === 0 || couvertes.includes(juridiction);
    });
  }

  protected choisir(juridiction: string, fournisseur: string): void {
    this.selection.update((s) => ({ ...s, [juridiction]: fournisseur }));
  }

  protected enregistrer(c: VueFournisseur): void {
    this.envoi.set(true);
    this.erreur.set('');
    this.confirmation.set('');
    this.http.put<VueFournisseur>(`${this.api}/${c.juridiction}`, { fournisseur: this.selection()[c.juridiction] }).subscribe({
      next: (vue) => {
        this.envoi.set(false);
        // Un enregistrement n'est offert qu'une fois les données affichées : elles sont là.
        this.donnees.update((d) => ({ ...d!, choix: d!.choix.map((x) => (x.juridiction === vue.juridiction ? vue : x)) }));
        this.confirmation.set('fournisseurs.enregistre');
      },
      error: (e: HttpErrorResponse) => {
        this.envoi.set(false);
        const type = String(e.error?.type ?? '').replace(/^.*\//, '');
        this.erreur.set(MESSAGES_CHOIX[type] ?? 'fournisseurs.erreurChoix');
      },
    });
  }
}
