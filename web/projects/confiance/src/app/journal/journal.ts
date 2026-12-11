import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { LangueService, TraductionService } from '@vinasign/commun';
import { ConsoleApi, EntreeJournal, FiltreJournal, VerdictExportJournal, VerificationJournal } from '../console.api';
import { ReferentielsConsole } from '../referentiels-console';
import { dateHeure, empreinteAbregee, instantUtc } from '../formats';
import { messageRefus } from '../revocations/refus';

/** Corps d'un problème relu depuis le texte de la réponse ; un texte qui n'est pas du JSON n'a pas de type. */
function problemeLu(contenu: string): unknown {
  try {
    return JSON.parse(contenu);
  } catch {
    return null;
  }
}

/**
 * Écran 04 « Journal des opérations de confiance » (VS-155) : intégrité de la chaîne vérifiée à chaque consultation,
 * filtres appliqués par un bouton (3.2.2), pagination par curseur, export JSON signé (scellé et ancré par des jetons
 * VinaSign Time) et vérification d'un export reçu. Aucun signataire n'y figure : les acteurs sont des membres du
 * personnel, désignés par leur nom quand la plateforme le connaît.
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
  protected readonly fichier = signal<File | null>(null);
  protected readonly controle = signal<VerdictExportJournal | null>(null);
  protected readonly erreurControle = signal('');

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

  /** Export JSON signé, enregistré par le navigateur ; il se vérifie hors de la console comme dans le panneau. */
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
      error: (e: HttpErrorResponse) => this.refusExport(e),
    });
  }

  /** Un export attendu en binaire rend aussi son problème RFC 9457 en binaire : il faut le relire pour en savoir le type. */
  private refusExport(e: HttpErrorResponse): void {
    const corps: unknown = e.error;
    if (!(corps instanceof Blob)) {
      this.erreur.set(messageRefus(e, 'journal.erreurExport'));
      return;
    }
    corps.text().then(
      (contenu) => this.erreur.set(messageRefus({ error: problemeLu(contenu) }, 'journal.erreurExport')),
      () => this.erreur.set('journal.erreurExport'),
    );
  }

  /** Le choix d'un fichier ne soumet rien (3.2.2) : il efface seulement le verdict d'un fichier précédent. */
  protected choisir(e: Event): void {
    this.fichier.set((e.target as HTMLInputElement).files?.item(0) ?? null);
    this.controle.set(null);
    this.erreurControle.set('');
  }

  /** Soumet le fichier choisi, tel quel ; c'est la plateforme qui le relit et rend le verdict. */
  protected verifier(evenement: Event): void {
    evenement.preventDefault();
    this.controle.set(null);
    const fichier = this.fichier();
    if (fichier === null) {
      this.erreurControle.set('journal.verifier.choisir');
      return;
    }
    this.erreurControle.set('');
    fichier.text().then(
      (contenu) => this.api.verifierExport(contenu).subscribe({
        next: (v) => this.controle.set(v),
        error: (e: unknown) => this.erreurControle.set(messageRefus(e, 'journal.verifier.erreur')),
      }),
      () => this.erreurControle.set('journal.verifier.lecture'),
    );
  }

  /** Rang que le verdict met en cause : l'entrée où la chaîne rompt, ou celle dont le jeton d'ancrage est invalide. */
  protected rangFautif(c: VerdictExportJournal): number | null {
    if (c.verdict === 'rupture') {
      return c.rupture;
    }
    return c.verdict === 'jeton-invalide' ? c.rangJetonInvalide : null;
  }

  /** Motif du jeton mis en cause : l'ancrage invalide, ou le sceau de l'export. */
  protected motifFautif(c: VerdictExportJournal): string | null {
    if (c.verdict === 'jeton-invalide') {
      return c.ancrages.find((a) => a.rang === c.rangJetonInvalide)?.motif ?? null;
    }
    return c.verdict === 'sceau-invalide' ? (c.sceau?.motif ?? null) : null;
  }

  protected ancragesValides(c: VerdictExportJournal): number {
    return c.ancrages.filter((a) => a.valide).length;
  }

  protected utc(iso: string | null): string {
    return iso === null ? '—' : instantUtc(iso);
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

  protected dateHeure(iso: string | null): string {
    return dateHeure(iso, this.langues.langue());
  }
}
