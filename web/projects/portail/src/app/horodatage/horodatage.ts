import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { CONFIGURATION, LangueService, TraductionService } from '@vinasign/commun';

/** Jetons remis à une application cliente dans le mois (GET /api/v1/timestamps/usage, VS-165). */
export interface UsageApplication {
  client: string;
  /** Absent si l'application n'est plus au registre : son identifiant de client la désigne. */
  nom: string | null;
  horodatages: number;
  dernierAppel: string;
}

/** Usage d'horodatage du mois ; `quota` absent : le plan est sans limite. */
export interface UsageHorodatage {
  mois: string;
  horodatages: number;
  quota: number | null;
  applications: UsageApplication[];
}

/** Portée OAuth exigée par POST /api/v1/timestamps : valeur du protocole, citée telle quelle. */
export const PORTEE_HORODATAGE = 'horodatage';

/** Route de l'appel montré à l'écran, celle de l'OpenAPI. */
export const ROUTE_HORODATAGE = '/api/v1/timestamps';

const MINUTE = 60_000;
const HEURE = 60 * MINUTE;
const JOUR = 24 * HEURE;

/**
 * Écran « Horodatage » (VS-165) de l'administrateur de l'organisation : jetons RFC 3161 émis ce mois-ci sur le quota du
 * plan, consommation par application cliente, et l'appel à intégrer. Le document ne transite jamais : l'application
 * n'envoie que son empreinte SHA-256.
 */
@Component({
  selector: 'app-horodatage',
  templateUrl: './horodatage.html',
  styleUrl: './horodatage.css',
})
export class Horodatage {
  private readonly http = inject(HttpClient);
  private readonly api = inject(CONFIGURATION).apiUrl + ROUTE_HORODATAGE;
  protected readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  protected readonly usage = signal<UsageHorodatage | null>(null);
  protected readonly erreur = signal(false);
  protected readonly portee = PORTEE_HORODATAGE;
  protected readonly route = ROUTE_HORODATAGE;

  constructor() {
    this.http.get<UsageHorodatage>(`${this.api}/usage`).subscribe({
      next: (u) => this.usage.set(u),
      error: () => this.erreur.set(true),
    });
  }

  /** « Mars 2027 » : le mois AAAA-MM dans la langue courante. */
  protected mois(u: UsageHorodatage): string {
    const texte = new Intl.DateTimeFormat(this.langues.langue(), { month: 'long', year: 'numeric', timeZone: 'UTC' })
      .format(new Date(`${u.mois}-01T00:00:00Z`));
    return texte.charAt(0).toLocaleUpperCase(this.langues.langue()) + texte.slice(1);
  }

  protected nombre(n: number): string {
    return new Intl.NumberFormat(this.langues.langue()).format(n);
  }

  /** Jetons au-delà du quota ; zéro sans quota. */
  protected depassement(u: UsageHorodatage): number {
    return u.quota === null ? 0 : Math.max(0, u.horodatages - u.quota);
  }

  protected nom(a: UsageApplication): string {
    return a.nom ?? a.client;
  }

  /** « il y a 3 min », « il y a 2 h », « hier » : l'écart au moment de l'affichage, dans la langue courante. */
  protected depuis(iso: string): string {
    const ecart = new Date(iso).getTime() - Date.now();
    const format = new Intl.RelativeTimeFormat(this.langues.langue(), { numeric: 'auto', style: 'short' });
    if (Math.abs(ecart) < HEURE) {
      return format.format(Math.round(ecart / MINUTE), 'minute');
    }
    if (Math.abs(ecart) < JOUR) {
      return format.format(Math.round(ecart / HEURE), 'hour');
    }
    return format.format(Math.round(ecart / JOUR), 'day');
  }

  /**
   * Appel à intégrer, tel que l'OpenAPI le décrit : l'empreinte SHA-256 en JSON, le jeton RFC 3161 rendu en base64. Les
   * valeurs à remplacer sont nommées dans la langue courante.
   */
  protected appel(): string {
    const t = (cle: string) => this.i18n.t(cle);
    return [
      `POST ${this.route}`,
      `Authorization: Bearer <${t('horodatage.code.jeton')}>`,
      'Content-Type: application/json',
      '',
      `{"sha256": "<${t('horodatage.code.empreinte')}>"}`,
      '',
      `→ 200 application/json`,
      `{"jeton": "<${t('horodatage.code.reponse')}>", "horodatage": "…", "numeroSerie": "…"}`,
    ].join('\n');
  }

  /** Date et heure complètes du dernier appel, pour la bulle et le nom accessible. */
  protected instant(iso: string): string {
    return new Intl.DateTimeFormat(this.langues.langue(), { dateStyle: 'long', timeStyle: 'short' }).format(new Date(iso));
  }
}
