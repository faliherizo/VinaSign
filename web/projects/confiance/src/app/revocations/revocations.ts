import { Component, computed, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { LangueService, TraductionService } from '@vinasign/commun';
import { CertificatEmis, ConsoleApi, RevocationSuivie, ValeurConfiance, typeProbleme } from '../console.api';
import { ReferentielsConsole } from '../referentiels-console';
import { date, dateHeure, nomCommun, numeroSerie } from '../formats';
import { EtapesRevocation } from './etapes';
import { messageRefus } from './refus';

/**
 * Écran 03 « Révoquer un certificat », saisie (VS-174, VS-156) : le certificat est retrouvé par son numéro de série et
 * montré, le motif vient du référentiel (la date de compromission n'est demandée que si son attribut l'exige), puis la
 * demande attend une seconde personne. Les demandes des autres officiers, à confirmer, sont listées en tête.
 */
@Component({
  selector: 'app-revocations',
  imports: [RouterLink, EtapesRevocation],
  templateUrl: './revocations.html',
  styleUrl: './revocations.css',
})
export class Revocations {
  private readonly api = inject(ConsoleApi);
  private readonly router = inject(Router);
  private readonly langues = inject(LangueService);
  protected readonly ref = inject(ReferentielsConsole);
  protected readonly i18n = inject(TraductionService);
  protected readonly motifs = this.ref.valeurs('motif-revocation');
  protected readonly enAttente = signal<readonly RevocationSuivie[]>([]);
  protected readonly numero = signal('');
  protected readonly trouves = signal<readonly CertificatEmis[] | null>(null);
  protected readonly choisi = signal<CertificatEmis | null>(null);
  protected readonly motif = signal('');
  protected readonly dateCompromission = signal('');
  protected readonly erreurs = signal<Readonly<Record<string, string>>>({});
  protected readonly envoi = signal(false);
  protected readonly exigeDate = computed(() => this.ref.valeur('motif-revocation', this.motif())?.attributs['exigeDateCompromission'] === true);

  constructor() {
    this.ref.valeurs('etat-service-confiance');
    this.api.enAttente().subscribe({ next: (r) => this.enAttente.set(r), error: () => this.enAttente.set([]) });
  }

  protected rechercher(evenement: Event): void {
    evenement.preventDefault();
    this.trouves.set(null);
    this.choisi.set(null);
    const numero = this.numero().trim();
    if (numero === '') {
      this.erreurs.set({ numero: 'revocation.numeroRequis' });
      return;
    }
    this.erreurs.set({});
    this.api.certificats(numero).subscribe({
      next: (c) => { this.trouves.set(c); this.choisi.set(c.length === 1 ? c[0] : null); },
      error: (e: unknown) => this.erreurs.set({ numero: typeProbleme(e) === 'confiance-introuvable' ? 'revocation.introuvable' : messageRefus(e, 'revocation.erreurRecherche') }),
    });
  }

  protected demander(evenement: Event): void {
    evenement.preventDefault();
    const c = this.choisi();
    const erreurs = this.verifier(c);
    this.erreurs.set(erreurs);
    if (c === null || Object.keys(erreurs).length > 0) {
      return;
    }
    this.envoi.set(true);
    this.api.demander({ autorite: c.autorite, numero: c.numero, motif: this.motif(),
      ...(this.exigeDate() ? { dateCompromission: new Date(this.dateCompromission()).toISOString() } : {}) }).subscribe({
      next: (r) => void this.router.navigate(['/revocations', r.operation.id]),
      error: (e: unknown) => { this.envoi.set(false); this.erreurs.set({ envoi: messageRefus(e, 'revocation.erreurEnvoi') }); },
    });
  }

  private verifier(c: CertificatEmis | null): Record<string, string> {
    const erreurs: Record<string, string> = {};
    if (c === null) {
      erreurs['numero'] = this.trouves() === null ? 'revocation.chercherDabord' : 'revocation.choisirCertificat';
    } else if (c.revoqueLe != null) { // absent quand le serveur omet les nuls : non révoqué
      erreurs['numero'] = 'revocation.dejaRevoque';
    }
    if (this.motif() === '') {
      erreurs['motif'] = 'revocation.motifRequis';
    }
    if (this.exigeDate() && (this.dateCompromission() === '' || new Date(this.dateCompromission()).getTime() > Date.now())) {
      erreurs['date'] = 'revocation.dateRequise';
    }
    return erreurs;
  }

  protected annuler(): void {
    this.numero.set('');
    this.trouves.set(null);
    this.choisi.set(null);
    this.motif.set('');
    this.dateCompromission.set('');
    this.erreurs.set({});
  }

  protected valeur(e: Event): string {
    return (e.target as HTMLInputElement).value;
  }

  protected description(v: ValeurConfiance): string {
    return this.ref.description(v);
  }

  /** Paramètre de la demande ; absent, il s'affiche vide plutôt que d'interrompre la liste. */
  protected param(r: RevocationSuivie, cle: string): string {
    const valeur: string | undefined = r.operation.parametres[cle];
    return valeur ?? '';
  }

  protected serie(hex: string): string {
    return numeroSerie(hex);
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
