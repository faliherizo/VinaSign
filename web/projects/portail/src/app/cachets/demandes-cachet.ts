import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { CONFIGURATION, LangueService, TraductionService } from '@vinasign/commun';
import { forkJoin } from 'rxjs';

/** Demande rendue par GET /api/v1/platform/seal-requests (VS-171, VS-172). */
export interface VueDemande {
  id: string;
  sujet: string;
  demandeur: string;
  demandeLe: string;
}

/** Motif de refus de l'autorité d'enregistrement, avec ses libellés par langue. */
export interface VueMotif {
  code: string;
  libelles: Record<string, string>;
}

/** Message affiché pour chaque refus de l'autorité, par type de problème (RFC 9457) ; un autre type reste générique. */
export const MESSAGES_REFUS: Record<string, string> = {
  'approbateur-non-distinct': 'cachets.nonDistinct',
  'demande-deja-decidee': 'cachets.dejaDecidee',
  'motif-refus-inconnu': 'cachets.motifInconnu',
  'cachet-sans-demande-en-attente': 'cachets.plusEnAttente',
};

/**
 * Écran « Demandes de cachet » (VS-171, VS-172) de l'opérateur d'enregistrement : cachets d'organisation déposés à l'AC
 * Vina, à approuver ou à refuser avec un motif de l'autorité. L'opérateur ne peut pas décider d'un cachet qu'il a
 * lui-même demandé en validant l'organisation : l'autorité le refuse, l'écran le dit.
 */
@Component({
  selector: 'app-demandes-cachet',
  templateUrl: './demandes-cachet.html',
  styleUrl: './demandes-cachet.css',
})
export class DemandesCachet {
  private readonly http = inject(HttpClient);
  private readonly api = inject(CONFIGURATION).apiUrl + '/api/v1/platform/seal-requests';
  protected readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  protected readonly demandes = signal<VueDemande[] | null>(null);
  protected readonly motifs = signal<VueMotif[]>([]);
  protected readonly inactif = signal(false);
  protected readonly erreur = signal('');
  protected readonly confirmation = signal('');
  protected readonly envoi = signal(false);
  protected readonly choix = signal<Partial<Record<string, string>>>({});

  constructor() {
    this.charger();
  }

  private charger(): void {
    forkJoin({ demandes: this.http.get<VueDemande[]>(this.api), motifs: this.http.get<VueMotif[]>(this.api + '/refusal-reasons') }).subscribe({
      next: ({ demandes, motifs }) => { this.demandes.set(demandes); this.motifs.set(motifs); },
      error: (e: HttpErrorResponse) => {
        if (e.status === 404 && e.error?.type?.endsWith('cachets-organisation-inactifs')) {
          this.inactif.set(true);
        } else {
          this.erreur.set('cachets.erreur');
        }
      },
    });
  }

  protected libelle(m: VueMotif): string {
    return m.libelles[this.langues.langue()] ?? Object.values(m.libelles)[0] ?? m.code;
  }

  protected choisir(id: string, motif: string): void {
    this.choix.update((c) => ({ ...c, [id]: motif }));
  }

  protected date(iso: string): string {
    return new Intl.DateTimeFormat(this.langues.langue(), { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(iso));
  }

  protected approuver(d: VueDemande): void {
    this.decider(this.http.post<void>(`${this.api}/${d.id}/approval`, null), 'cachets.approuve');
  }

  protected refuser(d: VueDemande): void {
    this.decider(this.http.post<void>(`${this.api}/${d.id}/refusal`, { motif: this.choix()[d.id] }), 'cachets.refuse');
  }

  private decider(envoi: ReturnType<HttpClient['post']>, succes: string): void {
    this.envoi.set(true);
    this.erreur.set('');
    this.confirmation.set('');
    envoi.subscribe({
      next: () => { this.envoi.set(false); this.confirmation.set(succes); this.charger(); },
      error: (e: HttpErrorResponse) => {
        this.envoi.set(false);
        const type = String(e.error?.type ?? '').replace(/^.*\//, '');
        this.erreur.set(MESSAGES_REFUS[type] ?? 'cachets.erreurDecision');
      },
    });
  }
}
