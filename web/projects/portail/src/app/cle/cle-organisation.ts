import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, effect, inject, signal } from '@angular/core';
import { CONFIGURATION, LangueService, ListeReferentiel, ReferentielService, TraductionService } from '@vinasign/commun';

/** Clé retenue par l'organisation, rendue par GET /api/v1/organisation/data-key (VS-133) ; jamais la clé de données. */
export interface VueCle {
  coffre: string;
  uriCle: string;
  version: number;
  creeeLe: string;
}

/** Message de chaque refus du serveur, par type de problème (RFC 9457). */
export const MESSAGES_CLE: Record<string, string> = {
  'cle-organisation-inaccessible': 'cle.inaccessible',
};

type Defauts = Partial<Record<'coffre' | 'uri', string>>;

/**
 * Écran « Clé de l'organisation » (VS-133) : l'administrateur désigne le coffre et la clé qui enveloppe les clés de
 * données de ses documents. VinaSign éprouve la clé avant de la retenir ; la révoquer rend les documents illisibles.
 */
@Component({
  selector: 'app-cle-organisation',
  imports: [ListeReferentiel],
  templateUrl: './cle-organisation.html',
  styleUrl: './cle-organisation.css',
})
export class CleOrganisation {
  private readonly http = inject(HttpClient);
  private readonly api = inject(CONFIGURATION).apiUrl + '/api/v1/organisation/data-key';
  protected readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  protected readonly charge = signal(false);
  protected readonly actuelle = signal<VueCle | null>(null);
  protected readonly coffre = signal('');
  protected readonly uri = signal('');
  protected readonly defauts = signal<Defauts>({});
  protected readonly erreur = signal('');
  protected readonly confirmation = signal('');
  protected readonly envoi = signal(false);
  private readonly referentiels = inject(ReferentielService);
  private readonly libellesCoffres = signal<Record<string, string>>({});

  constructor() {
    // Libellé du coffre retenu dans la langue courante ; à défaut (référentiel indisponible), son code.
    effect(() => this.referentiels.referentiel('coffre-cles', this.langues.langue()).subscribe({
      next: (r) => this.libellesCoffres.set(Object.fromEntries(r.valeurs.map((v) => [v.code, v.libelle]))),
      error: () => this.libellesCoffres.set({}),
    }));
    this.http.get<VueCle>(this.api).subscribe({
      next: (c) => {
        this.actuelle.set(c);
        this.charge.set(true);
      },
      // 404 : aucune clé retenue, les documents sont stockés sans clé de l'organisation.
      error: (e: HttpErrorResponse) => (e.status === 404 ? this.charge.set(true) : this.erreur.set('cle.erreur')),
    });
  }

  protected libelleCoffre(code: string): string {
    return this.libellesCoffres()[code] ?? code;
  }

  protected depuis(c: VueCle): string {
    return new Date(c.creeeLe).toLocaleString(this.langues.langue(), { dateStyle: 'long', timeStyle: 'short' });
  }

  protected retenir(): void {
    this.erreur.set('');
    this.confirmation.set('');
    const defauts: Defauts = {};
    if (!this.coffre()) {
      defauts.coffre = 'cle.coffreRequis';
    }
    const uri = this.uri().trim();
    if (uri === '' || uri.length > 400) {
      defauts.uri = 'cle.uriRequise';
    }
    this.defauts.set(defauts);
    if (Object.keys(defauts).length > 0) {
      this.erreur.set('cle.aCorriger');
      return;
    }
    this.envoi.set(true);
    this.http.put<VueCle>(this.api, { coffre: this.coffre(), uriCle: uri }).subscribe({
      next: (c) => {
        this.envoi.set(false);
        this.actuelle.set(c);
        this.uri.set('');
        this.confirmation.set('cle.retenue');
      },
      error: (e: HttpErrorResponse) => {
        this.envoi.set(false);
        const type = String(e.error?.type ?? '').replace(/^.*\//, '');
        this.erreur.set(MESSAGES_CLE[type] ?? 'cle.erreurEnregistrement');
      },
    });
  }
}
