import { Component, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LangueService, TraductionService } from '@vinasign/commun';
import { CertificatEmis, ConsoleApi, RevocationSuivie } from '../console.api';
import { ReferentielsConsole } from '../referentiels-console';
import { dateHeure, nomCommun, numeroSerie } from '../formats';
import { EtapesRevocation } from './etapes';
import { messageRefus } from './refus';

/** Étape courante de la progression selon l'état de l'opération contrôlée (machine d'états du double contrôle). */
const ETAPE: Readonly<Record<string, number>> = { proposee: 1, approuvee: 2 };

/**
 * Écran 03 « Révocation à confirmer » (VS-156, VS-174) : la seconde personne relit le certificat et le motif, puis
 * confirme ou rejette ; rien n'est publié avant. La personne qui a demandé voit la même page sans pouvoir décider : le
 * service de confiance le refuserait de toute façon.
 */
@Component({
  selector: 'app-revocation-a-confirmer',
  imports: [RouterLink, EtapesRevocation],
  templateUrl: './revocation-a-confirmer.html',
  styleUrl: './revocations.css',
})
export class RevocationAConfirmer {
  private readonly api = inject(ConsoleApi);
  private readonly langues = inject(LangueService);
  protected readonly ref = inject(ReferentielsConsole);
  protected readonly i18n = inject(TraductionService);
  readonly id = input.required<string>();
  protected readonly vue = signal<RevocationSuivie | null>(null);
  protected readonly certificat = signal<CertificatEmis | null>(null);
  protected readonly erreur = signal('');
  protected readonly annonce = signal('');
  protected readonly envoi = signal(false);
  protected readonly parametre = (cle: string) => this.vue()?.operation.parametres[cle] ?? '';

  constructor() {
    this.ref.valeurs('motif-revocation');
    this.ref.valeurs('etat-service-confiance');
    effect(() => this.charger(this.id()));
  }

  private charger(id: string): void {
    this.api.revocation(id).subscribe({
      next: (v) => {
        this.vue.set(v);
        this.api.certificats(v.operation.parametres['numero'] ?? '').subscribe({
          next: (c) => this.certificat.set(c.find((x) => x.autorite === v.operation.parametres['autorite']) ?? null),
          error: () => this.certificat.set(null),
        });
      },
      error: (e: unknown) => this.erreur.set(messageRefus(e, 'controle.erreur')),
    });
  }

  protected confirmer(): void {
    this.decider(this.api.confirmer(this.id()), 'controle.confirmee');
  }

  protected rejeter(): void {
    this.decider(this.api.rejeter(this.id()), 'controle.rejetee');
  }

  private decider(envoi: ReturnType<ConsoleApi['confirmer']>, succes: string): void {
    this.envoi.set(true);
    this.erreur.set('');
    envoi.subscribe({
      next: (v) => { this.envoi.set(false); this.vue.set(v); this.annonce.set(this.i18n.t(succes)); },
      error: (e: unknown) => { this.envoi.set(false); this.erreur.set(messageRefus(e, 'controle.erreurDecision')); },
    });
  }

  protected etape(v: RevocationSuivie): number {
    return ETAPE[v.operation.etat] ?? 1;
  }

  protected serie(hex: string): string {
    return numeroSerie(hex);
  }

  protected nom(dn: string): string {
    return nomCommun(dn);
  }

  protected dateHeure(iso: string | null): string {
    return dateHeure(iso, this.langues.langue());
  }
}
