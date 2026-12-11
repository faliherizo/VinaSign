import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LangueService, TraductionService } from '@vinasign/commun';
import { ConsoleApi, DemandeCachet } from '../console.api';
import { date, nomCommun } from '../formats';
import { messageRefusDemande } from './refus-demandes';

/**
 * Écran 02 « Demandes de certificats », liste (VS-171, VS-172, VS-156) : les cachets d'organisation déposés à
 * l'autorité d'enregistrement, en attente d'un opérateur. Celles que la personne connectée a demandées sont signalées
 * d'emblée : un autre opérateur doit les décider.
 */
@Component({
  selector: 'app-demandes',
  imports: [RouterLink],
  templateUrl: './demandes.html',
  styleUrl: './demandes.css',
})
export class Demandes {
  private readonly api = inject(ConsoleApi);
  private readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  protected readonly demandes = signal<readonly DemandeCachet[] | null>(null);
  protected readonly erreur = signal('');

  constructor() {
    this.api.demandes().subscribe({
      next: (d) => this.demandes.set(d),
      error: (e: unknown) => this.erreur.set(messageRefusDemande(e, 'demandes.erreur')),
    });
  }

  protected nom(dn: string): string {
    return nomCommun(dn);
  }

  protected date(iso: string): string {
    return date(iso, this.langues.langue());
  }
}
