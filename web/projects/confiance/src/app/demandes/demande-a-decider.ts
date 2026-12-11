import { Component, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { LangueService, TraductionService } from '@vinasign/commun';
import { Observable } from 'rxjs';
import { ConsoleApi, DemandeCachet, MotifRefusDemande } from '../console.api';
import { date, dateHeure, nomCommun } from '../formats';
import { messageRefusDemande } from './refus-demandes';

/**
 * Écran 02 « Demandes de certificats », détail (VS-171, VS-172, VS-156) : tout ce qu'il faut pour décider (organisation
 * vérifiée, nom distinctif, AC et profil, clé dans le module), puis approuver ou refuser avec un motif de l'autorité.
 * Le serveur dit si la personne connectée peut décider : sinon le bandeau l'explique avant tout clic, et l'autorité
 * refuserait de toute façon.
 */
@Component({
  selector: 'app-demande-a-decider',
  imports: [RouterLink],
  templateUrl: './demande-a-decider.html',
  styleUrl: './demandes.css',
})
export class DemandeADecider {
  private readonly api = inject(ConsoleApi);
  private readonly langues = inject(LangueService);
  protected readonly i18n = inject(TraductionService);
  readonly id = input.required<string>();
  protected readonly demande = signal<DemandeCachet | null>(null);
  protected readonly motifs = signal<readonly MotifRefusDemande[]>([]);
  protected readonly motif = signal('');
  protected readonly erreurMotif = signal(false);
  protected readonly erreur = signal('');
  protected readonly decidee = signal('');
  protected readonly envoi = signal(false);

  constructor() {
    this.api.motifsRefus().subscribe({ next: (m) => this.motifs.set(m), error: () => this.motifs.set([]) });
    effect(() => this.charger(this.id()));
  }

  private charger(id: string): void {
    this.api.demande(id).subscribe({
      next: (d) => this.demande.set(d),
      error: (e: unknown) => this.erreur.set(messageRefusDemande(e, 'demandes.erreur')),
    });
  }

  protected approuver(): void {
    this.decider(this.api.approuver(this.id()), 'demandes.approuvee');
  }

  protected refuser(evenement: Event): void {
    evenement.preventDefault();
    if (this.motif() === '') {
      this.erreurMotif.set(true);
      document.getElementById('motif-refus')?.focus();
      return;
    }
    this.erreurMotif.set(false);
    this.decider(this.api.refuser(this.id(), this.motif()), 'demandes.refusee');
  }

  private decider(envoi: Observable<void>, succes: string): void {
    this.envoi.set(true);
    this.erreur.set('');
    envoi.subscribe({
      next: () => { this.envoi.set(false); this.decidee.set(succes); },
      error: (e: unknown) => { this.envoi.set(false); this.erreur.set(messageRefusDemande(e, 'demandes.erreurDecision')); },
    });
  }

  protected choisir(e: Event): void {
    this.motif.set((e.target as HTMLSelectElement).value);
    this.erreurMotif.set(false);
  }

  protected libelle(m: MotifRefusDemande): string {
    return m.libelles[this.langues.langue()] ?? Object.values(m.libelles)[0] ?? m.code;
  }

  /** Raison stable rendue par le serveur ; une raison inconnue de l'écran reste dite, sans détail. */
  protected raison(d: DemandeCachet): string {
    return d.raison === 'meme-personne' ? 'demandes.raison.memePersonne' : 'demandes.raison.autre';
  }

  protected demandeur(d: DemandeCachet): string {
    const nom = d.demandeurNom ?? d.demandeur;
    return d.demandeeParMoi ? `${this.i18n.t('demandes.vous')} (${nom})` : nom;
  }

  protected nom(dn: string): string {
    return nomCommun(dn);
  }

  protected date(iso: string | null): string {
    return date(iso, this.langues.langue());
  }

  protected dateHeure(iso: string): string {
    return dateHeure(iso, this.langues.langue());
  }
}
