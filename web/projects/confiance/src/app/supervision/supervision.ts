import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LangueService, SessionPortail, TraductionService } from '@vinasign/commun';
import { ConsoleApi, Horodatage, SupervisionSite, typeProbleme } from '../console.api';
import { ReferentielsConsole } from '../referentiels-console';
import { date, dateHeure, duree, heure, millisecondes, nomCommun } from '../formats';
import { ROLES } from '../roles';
import { Incidents } from './incidents';

/** Intervalle de rafraîchissement des mesures (maquette 01) ; la tolérance et les seuils viennent des services. */
export const RAFRAICHISSEMENT_MS = 30_000;

/**
 * Écran 01 « Supervision de la confiance » (VS-161, VS-164, VS-182, VS-153) : dit en un coup d'œil si Vina peut signer,
 * horodater et répondre sur le statut des certificats ; un site suspendu ou injoignable est annoncé une fois, en alerte.
 */
@Component({
  selector: 'app-supervision',
  imports: [RouterLink, Incidents],
  templateUrl: './supervision.html',
  styleUrl: './supervision.css',
})
export class Supervision {
  private readonly api = inject(ConsoleApi);
  protected readonly ref = inject(ReferentielsConsole);
  protected readonly i18n = inject(TraductionService);
  private readonly langues = inject(LangueService);
  private readonly session = inject(SessionPortail);
  protected readonly sites = signal<readonly SupervisionSite[] | null>(null);
  protected readonly lueA = signal<Date | null>(null);
  protected readonly annonce = signal('');
  protected readonly erreur = signal('');
  private empreinte = '';

  /** Sites qui ne servent plus de jetons : injoignables ou d'état de tonalité « erreur ». */
  protected readonly suspendus = computed(() => (this.sites() ?? []).filter((s) => !s.joignable
    || (s.horodatage != null && this.ref.tonalite(s.horodatage.etat) === 'erreur')));

  constructor() {
    this.ref.valeurs('etat-service-confiance');
    this.lire();
    const minuterie = setInterval(() => this.lire(), RAFRAICHISSEMENT_MS);
    inject(DestroyRef).onDestroy(() => clearInterval(minuterie));
  }

  private lire(): void {
    this.api.supervision().subscribe({
      next: (sites) => {
        const empreinte = sites.map((s) => `${s.site}:${s.joignable}:${s.horodatage?.etat}:${s.statut?.etat}`).join('|');
        if (this.empreinte !== '' && empreinte !== this.empreinte) {
          this.annonce.set(this.i18n.t('supervision.changement'));
        }
        this.empreinte = empreinte;
        this.sites.set(sites);
        this.lueA.set(new Date());
        this.erreur.set('');
      },
      error: (e: unknown) => this.erreur.set(typeProbleme(e) === 'console-confiance-inactive' ? 'console.inactive' : 'supervision.erreur'),
    });
  }

  protected officier(): boolean {
    return this.session.aLeRole(ROLES.officier);
  }

  /** Site qui n'émet plus : sa carte offre « Ouvrir l'incident » à l'officier de sécurité (maquette 01). */
  protected enErreur(s: SupervisionSite): boolean {
    return s.horodatage != null && this.ref.tonalite(s.horodatage.etat) === 'erreur';
  }

  protected voirMesures(s: SupervisionSite): boolean {
    return s.sources.length > 0 && s.horodatage != null && this.ref.tonalite(s.horodatage.etat) !== 'succes';
  }

  protected ms(valeur: number | null | undefined, signe = true): string {
    return millisecondes(valeur, this.langues.langue(), signe);
  }

  /** Statut et autorités : ceux du premier site joignable, qui sert les décisions. */
  protected reference(sites: readonly SupervisionSite[]): SupervisionSite | undefined {
    return sites.find((s) => s.joignable);
  }

  protected ecart(h: Horodatage): string {
    return `${this.ms(h.decalageMs)} (${this.i18n.t('supervision.tolerance')} ± ${this.ms(h.toleranceMs, false)})`;
  }

  protected sources(h: Horodatage): string {
    // Horloge non surveillée : le serveur omet les champs nuls, ils arrivent absents.
    if (h.sourcesRetenues == null || h.sourcesTotal == null) {
      return '—';
    }
    return `${h.sourcesRetenues} ${this.i18n.t('supervision.sur')} ${h.sourcesTotal} ${this.i18n.t('supervision.synchronisees')}`;
  }

  /** Heure du dépassement et durée écoulée à l'instant où le site a mesuré. */
  protected depuis(iso: string, s: SupervisionSite): string {
    return `${heure(iso, this.langues.langue())} (${duree(iso, new Date(s.le))})`;
  }

  protected date(iso: string | null): string {
    return date(iso, this.langues.langue());
  }

  protected dateHeure(iso: string | null): string {
    return dateHeure(iso, this.langues.langue());
  }

  protected heure(iso: Date): string {
    return heure(iso.toISOString(), this.langues.langue());
  }

  protected nom(dn: string): string {
    return nomCommun(dn);
  }
}
