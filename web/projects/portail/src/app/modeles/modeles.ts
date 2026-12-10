import { Component, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Router } from '@angular/router';
import { LangueService, ListeReferentiel, TraductionService } from '@vinasign/commun';
import { ROLES } from '../app.routes';
import { SessionPortail } from '../connexion/session-portail';
import { CLE_IDEMPOTENCE } from '../enveloppes/nouvelle-enveloppe';
import { EnveloppesService } from '../enveloppes/enveloppes.service';
import { Observable, concatMap, map } from 'rxjs';
import { ModelesService, Personne, RoleModele, VueModele } from './modeles.service';

/** Problèmes que l'écran sait expliquer ; les autres reçoivent le message générique. */
export const MESSAGES_MODELES: Record<string, string> = {
  'modele-invalide': 'modeles.erreur.invalide',
  'role-en-double': 'modeles.erreur.roleEnDouble',
  'modele-modifie': 'modeles.erreur.modifie',
  'reference-externe-deja-utilisee': 'modeles.erreur.reference',
};

/** Saisie d'un rôle ; l'ordre est sa position dans la liste. */
interface SaisieRole {
  code: string;
  type: string;
  niveau: string;
}

/**
 * Modèles d'enveloppe (VS-062) : la liste, la création d'un modèle (rôles, type de signataire, niveau exigé) et la création
 * d'une enveloppe à partir d'un modèle en nommant la personne de chaque rôle. Le placement des zones reste celui de VS-060.
 */
@Component({
  selector: 'app-modeles',
  imports: [ListeReferentiel],
  templateUrl: './modeles.html',
  styleUrls: ['../enveloppes/enveloppes.css', './modeles.css'],
})
export class Modeles {
  private readonly modeles = inject(ModelesService);
  private readonly enveloppes = inject(EnveloppesService);
  private readonly router = inject(Router);
  private readonly cle = inject(CLE_IDEMPOTENCE);
  private readonly langues = inject(LangueService);
  private readonly session = inject(SessionPortail);
  protected readonly i18n = inject(TraductionService);
  protected readonly liste = signal<VueModele[] | null>(null);
  protected readonly echecChargement = signal(false);
  protected readonly peutGerer = this.session.aLeRole(ROLES.preparateur);
  protected readonly nom = signal('');
  protected readonly mode = signal('');
  protected readonly roles = signal<SaisieRole[]>([this.roleVide()]);
  protected readonly choisi = signal<VueModele | null>(null);
  protected readonly reference = signal('');
  protected readonly echeance = signal('');
  protected readonly personnes = signal<Personne[]>([]);
  protected readonly fichier = signal<File | null>(null);
  protected readonly erreur = signal<string | null>(null);
  protected readonly annonce = signal('');
  protected readonly envoi = signal(false);
  private cleUtilisation = this.cle();

  constructor() {
    this.charger();
  }

  protected texte(evenement: Event): string {
    return (evenement.target as HTMLInputElement).value;
  }

  protected modifierRole(rang: number, champ: keyof SaisieRole, valeur: string): void {
    this.roles.update((l) => l.map((r, i) => (i === rang ? { ...r, [champ]: valeur } : r)));
  }

  protected ajouterRole(): void {
    this.roles.update((l) => [...l, this.roleVide()]);
  }

  protected retirerRole(rang: number): void {
    this.roles.update((l) => l.filter((_, i) => i !== rang));
  }

  protected enregistrer(): void {
    if (this.envoi()) {
      return;
    }
    const roles: RoleModele[] = this.roles().map((r, i) => ({ code: r.code.trim(), ordre: i + 1, type: r.type, niveau: r.niveau || null }));
    this.debuter();
    this.modeles.creer({ nom: this.nom().trim(), mode: this.mode(), roles, champs: [] }).subscribe({
      next: (m) => {
        this.liste.update((l) => [...(l ?? []), m]);
        this.nom.set('');
        this.roles.set([this.roleVide()]);
        this.terminer(this.i18n.t('modeles.enregistre'));
      },
      error: (e: HttpErrorResponse) => this.echouer(e),
    });
  }

  protected choisir(modele: VueModele): void {
    this.choisi.set(modele);
    this.cleUtilisation = this.cle();
    this.erreur.set(null);
    this.personnes.set(modele.roles.map((r) => ({ role: r.code, nom: '', courriel: '', langue: this.langues.langue() })));
  }

  protected choisirFichier(evenement: Event): void {
    this.fichier.set((evenement.target as HTMLInputElement).files?.item(0) ?? null);
  }

  protected modifierPersonne(rang: number, champ: keyof Personne, valeur: string): void {
    this.personnes.update((l) => l.map((p, i) => (i === rang ? { ...p, [champ]: valeur } : p)));
  }

  protected utiliser(): void {
    const modele = this.choisi();
    const fichier = this.fichier();
    const expiresAt = this.expiration();
    if (modele === null || this.envoi() || !this.complet(expiresAt, fichier)) {
      return;
    }
    const signataires = this.personnes().map((p) => ({ ...p, nom: p.nom.trim(), courriel: p.courriel.trim() }));
    this.debuter();
    this.modeles.utiliser(modele.id, { externalReference: this.reference().trim(), expiresAt: expiresAt!, version: modele.version, signataires },
      this.cleUtilisation).pipe(concatMap((e) => this.deposer(e.id, fichier!))).subscribe({
      next: (id) => void this.router.navigate(['/enveloppes', id]),
      error: (e: HttpErrorResponse) => this.echouer(e),
    });
  }

  /** Échéance et document sont vérifiés avant tout appel : rien n'est créé pour une saisie que le serveur ne pourrait pas compléter. */
  private complet(expiresAt: string | null, fichier: File | null): boolean {
    if (expiresAt === null || fichier === null) {
      this.erreur.set(expiresAt === null ? 'modeles.erreur.echeance' : 'modeles.erreur.document');
      return false;
    }
    return true;
  }

  /** Dépôt du document par l'URL présignée, comme pour une enveloppe sans modèle ; le placement suit sur la page de l'enveloppe. */
  private deposer(id: string, fichier: File): Observable<string> {
    return this.enveloppes.demanderDepot(id).pipe(
      concatMap((d) => this.enveloppes.deposer(d.url, fichier).pipe(map(() => d.id))),
      concatMap((depot) => this.enveloppes.confirmerDepot(id, depot)),
      map(() => id));
  }

  /** Fin du jour choisi, à l'heure locale ; null tant qu'aucune date valable n'est saisie. */
  private expiration(): string | null {
    const echeance = new Date(this.echeance() + 'T23:59:59');
    return Number.isNaN(echeance.getTime()) ? null : echeance.toISOString();
  }

  private charger(): void {
    this.modeles.lister().subscribe({
      next: (l) => this.liste.set(l),
      error: () => this.echecChargement.set(true),
    });
  }

  private debuter(): void {
    this.envoi.set(true);
    this.erreur.set(null);
    this.annonce.set('');
  }

  private terminer(annonce: string): void {
    this.envoi.set(false);
    this.annonce.set(annonce);
  }

  /** Le serveur nomme le problème (fin du « type » du ProblemDetail) ; un problème non prévu tombe sur le message générique. */
  private echouer(e: HttpErrorResponse): void {
    this.envoi.set(false);
    const type = String((e.error as { type?: string } | null)?.type ?? '').replace(/^.*\//, '');
    this.erreur.set(MESSAGES_MODELES[type] ?? 'modeles.erreur.generique');
  }

  private roleVide(): SaisieRole {
    return { code: '', type: '', niveau: '' };
  }
}
