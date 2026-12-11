import { Component, inject, signal } from '@angular/core';
import { LangueService, TraductionService } from '@vinasign/commun';
import { ConsoleApi, EntreeJournal, FiltreJournal, VerificationJournal } from '../console.api';
import { ReferentielsConsole } from '../referentiels-console';
import { dateHeure, empreinteAbregee, instantUtc } from '../formats';
import { messageRefus } from '../revocations/refus';

/**
 * Écran 04 « Journal des opérations de confiance » (VS-155) : intégrité de la chaîne vérifiée à chaque consultation,
 * filtres appliqués par un bouton (3.2.2), pagination par curseur, export JSON chaîné. Aucun signataire n'y figure : les
 * acteurs sont des membres du personnel, désignés par leur nom quand la plateforme le connaît.
 */
@Component({
  selector: 'app-journal',
  templateUrl: './journal.html',
  styleUrl: './journal.css',
})
export class Journal {
  private readonly api = inject(ConsoleApi);
  private readonly langues = inject(LangueService);
  protected readonly ref = inject(ReferentielsConsole);
  protected readonly i18n = inject(TraductionService);
  protected readonly types = this.ref.valeurs('type-operation-confiance');
  protected readonly verification = signal<VerificationJournal | null>(null);
  protected readonly entrees = signal<readonly EntreeJournal[] | null>(null);
  protected readonly acteurs = signal<Readonly<Record<string, string>>>({});
  protected readonly suivant = signal<number | null>(null);
  protected readonly filtre = signal<FiltreJournal>({});
  protected readonly saisie = signal<{ operation: string; du: string; au: string }>({ operation: '', du: '', au: '' });
  protected readonly erreur = signal('');
  protected readonly annonce = signal('');

  constructor() {
    this.api.verification().subscribe({ next: (v) => this.verification.set(v), error: (e: unknown) => this.erreur.set(messageRefus(e, 'journal.erreur')) });
    this.lire({}, []);
  }

  /** Lit une page ; {@code deja} est la liste qu'elle prolonge (vide pour une nouvelle consultation). */
  private lire(filtre: FiltreJournal, deja: readonly EntreeJournal[]): void {
    this.api.journal(filtre).subscribe({
      next: (j) => {
        this.entrees.set([...deja, ...j.page.entrees]);
        this.acteurs.set({ ...(deja.length > 0 ? this.acteurs() : {}), ...j.acteurs });
        this.suivant.set(j.page.suivant);
        this.annonce.set(`${deja.length + j.page.entrees.length} ${this.i18n.t('journal.entreesAffichees')}`);
      },
      error: (e: unknown) => this.erreur.set(messageRefus(e, 'journal.erreur')),
    });
  }

  protected appliquer(evenement: Event): void {
    evenement.preventDefault();
    const s = this.saisie();
    if (s.du !== '' && s.au !== '' && s.au < s.du) {
      this.erreur.set('journal.periode');
      return;
    }
    this.erreur.set('');
    const filtre: FiltreJournal = { operation: s.operation, du: s.du, au: s.au };
    this.filtre.set(filtre);
    this.lire(filtre, []);
  }

  protected plusAnciennes(affichees: readonly EntreeJournal[], avant: number): void {
    this.lire({ ...this.filtre(), avant }, affichees);
  }

  protected modifier(cle: 'operation' | 'du' | 'au', e: Event): void {
    const valeur = (e.target as HTMLInputElement | HTMLSelectElement).value;
    this.saisie.update((s) => ({ ...s, [cle]: valeur }));
  }

  /** Export JSON chaîné, enregistré par le navigateur ; il se vérifie hors de la console. */
  protected exporter(): void {
    this.api.exporter().subscribe({
      next: (contenu) => {
        const adresse = URL.createObjectURL(contenu);
        const lien = document.createElement('a');
        lien.href = adresse;
        lien.download = 'journal-confiance.json';
        lien.click();
        URL.revokeObjectURL(adresse);
      },
      error: (e: unknown) => this.erreur.set(messageRefus(e, 'journal.erreurExport')),
    });
  }

  protected acteur(e: EntreeJournal): string {
    return this.acteurs()[e.acteur] ?? e.acteur;
  }

  protected instant(e: EntreeJournal): string {
    return instantUtc(e.instant);
  }

  protected abregee(empreinte: string): string {
    return empreinteAbregee(empreinte);
  }

  protected dateHeure(iso: string): string {
    return dateHeure(iso, this.langues.langue());
  }
}
