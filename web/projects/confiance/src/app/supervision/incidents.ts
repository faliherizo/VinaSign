import { Component, ElementRef, Injector, afterNextRender, computed, inject, input, signal, viewChild } from '@angular/core';
import { LangueService, SessionPortail, TraductionService } from '@vinasign/commun';
import { ConsoleApi, IncidentSuivi, SupervisionSite, ValeurConfiance, typeProbleme } from '../console.api';
import { ReferentielsConsole } from '../referentiels-console';
import { dateHeure } from '../formats';
import { messageRefus } from '../revocations/refus';
import { ROLES } from '../roles';

/** Longueur maximale du constat, celle que le service de confiance accepte. */
export const DESCRIPTION_MAX = 500;
const CAUSES = 'cause-incident-confiance';

/**
 * « Ouvrir l'incident » de la supervision (maquette 01, VS-206, VS-155) : l'officier de sécurité déclare la cause, tirée
 * du référentiel, le site et l'autorité touchés, et un constat sans donnée personnelle. Le service de confiance consigne
 * l'ouverture au journal chaîné et indique la procédure du plan de compromission quand la cause concerne une clé.
 * L'incident reste interne : rien n'est publié sur la page d'état. Les incidents ouverts sont lus par les trois rôles.
 */
@Component({
  selector: 'app-incidents',
  templateUrl: './incidents.html',
  styleUrl: './incidents.css',
})
export class Incidents {
  private readonly api = inject(ConsoleApi);
  private readonly langues = inject(LangueService);
  private readonly session = inject(SessionPortail);
  private readonly injecteur = inject(Injector);
  protected readonly ref = inject(ReferentielsConsole);
  protected readonly i18n = inject(TraductionService);
  readonly sites = input<readonly SupervisionSite[]>([]);
  protected readonly causes = this.ref.valeurs(CAUSES);
  protected readonly ouverts = signal<readonly IncidentSuivi[] | null>(null);
  protected readonly formulaire = signal(false);
  protected readonly cause = signal('');
  protected readonly site = signal('');
  protected readonly autorite = signal('');
  protected readonly description = signal('');
  protected readonly erreurs = signal<Readonly<Record<string, string>>>({});
  protected readonly envoi = signal(false);
  protected readonly annonce = signal('');
  protected readonly dernier = signal<IncidentSuivi | null>(null);
  protected readonly max = DESCRIPTION_MAX;
  /** Autorités supervisées, une fois chacune, dans l'ordre des sites. */
  protected readonly autorites = computed(() => [...new Set(this.sites().flatMap((s) => s.autorites.map((a) => a.code)))]);
  private readonly titre = viewChild<ElementRef<HTMLElement>>('titreFormulaire');
  private readonly bouton = viewChild<ElementRef<HTMLElement>>('boutonOuvrir');

  constructor() {
    this.api.incidents().subscribe({ next: (l) => this.ouverts.set(l), error: () => this.ouverts.set([]) });
  }

  protected peutOuvrir(): boolean {
    return this.session.aLeRole(ROLES.officier);
  }

  /** Ouvre le formulaire, le site touché déjà choisi quand l'appel vient de sa carte ; le focus va au formulaire. */
  ouvrir(site = ''): void {
    this.reinitialiser();
    this.site.set(site);
    this.formulaire.set(true);
    afterNextRender(() => this.titre()?.nativeElement.focus(), { injector: this.injecteur });
  }

  protected fermer(): void {
    this.formulaire.set(false);
    this.reinitialiser();
    afterNextRender(() => this.bouton()?.nativeElement.focus(), { injector: this.injecteur });
  }

  private reinitialiser(): void {
    this.cause.set('');
    this.site.set('');
    this.autorite.set('');
    this.description.set('');
    this.erreurs.set({});
  }

  protected declarer(evenement: Event): void {
    evenement.preventDefault();
    const erreurs = this.verifier();
    this.erreurs.set(erreurs);
    const premier = Object.keys(erreurs)[0];
    if (premier !== undefined) {
      afterNextRender(() => document.getElementById(`incident-${premier}-champ`)?.focus(), { injector: this.injecteur });
      return;
    }
    this.envoi.set(true);
    this.api.ouvrirIncident({ cause: this.cause(), description: this.description().trim(),
      ...(this.site() ? { site: this.site() } : {}), ...(this.autorite() ? { autorite: this.autorite() } : {}) }).subscribe({
      next: (i) => {
        this.envoi.set(false);
        this.ouverts.update((l) => [i, ...(l ?? [])]);
        this.dernier.set(i);
        this.annonce.set(this.i18n.t('incident.ouvert'));
        this.fermer();
      },
      error: (e: unknown) => { this.envoi.set(false); this.erreurs.set({ envoi: this.refus(e) }); },
    });
  }

  /** Une déclaration refusée comme invalide l'est pour sa cause ou son constat : le message le dit. */
  private refus(e: unknown): string {
    return typeProbleme(e) === 'parametres-confiance-invalides' ? 'incident.parametres' : messageRefus(e, 'incident.erreurEnvoi');
  }

  private verifier(): Record<string, string> {
    const erreurs: Record<string, string> = {};
    if (this.cause() === '') {
      erreurs['cause'] = 'incident.causeRequise';
    }
    const texte = this.description().trim();
    if (texte === '') {
      erreurs['description'] = 'incident.descriptionRequise';
    } else if (texte.includes('@')) {
      erreurs['description'] = 'incident.descriptionPersonnelle';
    }
    return erreurs;
  }

  protected valeur(e: Event): string {
    return (e.target as HTMLInputElement).value;
  }

  protected descriptionDe(v: ValeurConfiance): string {
    return this.ref.description(v);
  }

  protected libelleCause(code: string): string {
    return this.ref.libelle(CAUSES, code);
  }

  protected declarant(s: IncidentSuivi): string {
    return s.ouvertParMoi ? this.i18n.t('incident.vous') : (s.declarantNom ?? s.incident.declarant);
  }

  protected dateHeure(iso: string): string {
    return dateHeure(iso, this.langues.langue());
  }
}
