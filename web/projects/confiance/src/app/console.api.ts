import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { CONFIGURATION } from '@vinasign/commun';
import { Observable } from 'rxjs';

/** Vues rendues par /api/v1/platform/trust (VS-ADR-016) ; une mesure à null est inconnue, jamais nulle. */
export interface Horodatage {
  readonly etat: string;
  readonly decalageMs: number | null;
  readonly borneErreurMs: number | null;
  readonly toleranceMs: number;
  readonly synchronisee: boolean | null;
  readonly sourcesRetenues: number | null;
  readonly sourcesTotal: number | null;
  readonly dernierReleve: string | null;
  readonly horsToleranceDepuis: string | null;
  readonly p95Ms: number | null;
  readonly demandesFenetre: number;
  readonly fenetre: string | null;
}

export interface SourceTemps {
  readonly nom: string;
  readonly protocole: string;
  readonly ecartMs: number | null;
  readonly etat: string;
}

export interface Sonde {
  readonly autorite: string;
  readonly service: string;
  readonly etat: string;
  readonly prochaineMiseAJour: string | null;
  readonly le: string | null;
}

export interface CrlPubliee {
  readonly autorite: string;
  readonly numero: number;
  readonly publieeLe: string;
  readonly prochaine: string | null;
}

export interface AutoriteSupervisee {
  readonly code: string;
  readonly sujet: string;
  readonly emplacementCle: string;
  readonly fin: string;
  readonly usageJusquau: string | null;
  readonly etat: string;
}

export interface SupervisionSite {
  readonly site: string;
  readonly joignable: boolean;
  readonly le: string;
  readonly horodatage: Horodatage | null;
  readonly sources: readonly SourceTemps[];
  readonly statut: { readonly etat: string; readonly sondes: readonly Sonde[] } | null;
  readonly crl: readonly CrlPubliee[];
  readonly autorites: readonly AutoriteSupervisee[];
}

export interface ValeurConfiance {
  readonly code: string;
  readonly libelles: Readonly<Record<string, string>>;
  readonly attributs: Readonly<Record<string, unknown>>;
}

export interface CertificatEmis {
  readonly autorite: string;
  readonly numero: string;
  readonly profil: string;
  readonly debut: string;
  readonly fin: string;
  readonly etat: string;
  readonly revoqueLe: string | null;
  readonly motif: string | null;
  readonly titulaire: string;
}

export interface OperationControlee {
  readonly id: string;
  readonly nature: string;
  readonly objet: string;
  readonly parametres: Readonly<Record<string, string>>;
  readonly etat: string;
  readonly proposeur: string;
  readonly proposeeLe: string;
  readonly expireLe: string;
  readonly decideur: string | null;
  readonly decideeLe: string | null;
}

export interface RevocationSuivie {
  readonly operation: OperationControlee;
  readonly proposeurNom: string | null;
  readonly decideurNom: string | null;
  readonly demandeeParMoi: boolean;
}

export interface DemandeRevocation {
  readonly autorite: string;
  readonly numero: string;
  readonly motif: string;
  readonly dateCompromission?: string;
}

export interface EntreeJournal {
  readonly rang: number;
  readonly instant: string;
  readonly operation: string;
  readonly acteur: string;
  readonly objet: string;
  readonly details: Readonly<Record<string, string>>;
  readonly precedente: string;
  readonly empreinte: string;
}

export interface JournalConsulte {
  readonly page: { readonly entrees: readonly EntreeJournal[]; readonly suivant: number | null };
  readonly acteurs: Readonly<Record<string, string>>;
}

export interface VerificationJournal {
  readonly integre: boolean;
  readonly entrees: number;
  readonly rupture: number | null;
  readonly tete: string;
  readonly dernierAncrage: string | null;
}

/** Contrôle d'un jeton VinaSign Time de l'export : le sceau, ou un ancrage de la chaîne ; motif à null s'il est valide. */
export interface ControleJeton {
  readonly valide: boolean;
  readonly instant: string | null;
  readonly motif: string | null;
}

export interface ControleAncrage {
  readonly rang: number;
  readonly valide: boolean;
  readonly instant: string | null;
  readonly motif: string | null;
}

/** Verdict d'un export du journal soumis à la plateforme ; un ancien export (format /1) n'est pas scellé. */
export interface VerdictExportJournal {
  readonly format: string;
  readonly verdict: string;
  readonly entrees: number;
  readonly premierRang: number | null;
  readonly dernierRang: number | null;
  readonly rupture: number | null;
  readonly rangJetonInvalide: number | null;
  readonly scelle: boolean;
  readonly sceau: ControleJeton | null;
  readonly ancrages: readonly ControleAncrage[];
}

export interface FiltreJournal {
  readonly operation?: string;
  readonly du?: string;
  readonly au?: string;
  readonly avant?: number;
}

/** Accès de la console à la plateforme : le serveur relaie vers les services de confiance, qui décident de tout. */
@Injectable({ providedIn: 'root' })
export class ConsoleApi {
  private readonly http = inject(HttpClient);
  private readonly racine = inject(CONFIGURATION).apiUrl + '/api/v1/platform/trust';

  supervision(): Observable<SupervisionSite[]> {
    return this.http.get<SupervisionSite[]>(`${this.racine}/supervision`);
  }

  referentiel(type: string): Observable<ValeurConfiance[]> {
    return this.http.get<ValeurConfiance[]>(`${this.racine}/referentials/${encodeURIComponent(type)}`);
  }

  certificats(numero: string): Observable<CertificatEmis[]> {
    return this.http.get<CertificatEmis[]>(`${this.racine}/certificates/${encodeURIComponent(numero)}`);
  }

  enAttente(): Observable<RevocationSuivie[]> {
    return this.http.get<RevocationSuivie[]>(`${this.racine}/revocations`);
  }

  revocation(id: string): Observable<RevocationSuivie> {
    return this.http.get<RevocationSuivie>(`${this.racine}/revocations/${encodeURIComponent(id)}`);
  }

  demander(demande: DemandeRevocation): Observable<RevocationSuivie> {
    return this.http.post<RevocationSuivie>(`${this.racine}/revocations`, demande);
  }

  confirmer(id: string): Observable<RevocationSuivie> {
    return this.http.post<RevocationSuivie>(`${this.racine}/revocations/${encodeURIComponent(id)}/confirmation`, null);
  }

  rejeter(id: string): Observable<RevocationSuivie> {
    return this.http.post<RevocationSuivie>(`${this.racine}/revocations/${encodeURIComponent(id)}/rejection`, null);
  }

  journal(filtre: FiltreJournal): Observable<JournalConsulte> {
    let params = new HttpParams();
    for (const [cle, valeur] of Object.entries(filtre)) {
      if (valeur !== undefined && valeur !== '') {
        params = params.set(cle, String(valeur));
      }
    }
    return this.http.get<JournalConsulte>(`${this.racine}/journal`, { params });
  }

  verification(): Observable<VerificationJournal> {
    return this.http.get<VerificationJournal>(`${this.racine}/journal/verification`);
  }

  exporter(): Observable<Blob> {
    return this.http.get(`${this.racine}/journal/export`, { responseType: 'blob' });
  }

  /** Soumet le contenu brut d'un fichier d'export, tel quel : la plateforme le relit et rend son verdict. */
  verifierExport(contenu: string): Observable<VerdictExportJournal> {
    return this.http.post<VerdictExportJournal>(`${this.racine}/journal/export/verification`, contenu,
      { headers: { 'Content-Type': 'application/json' } });
  }
}

/** Type d'un problème RFC 9457 rendu par la plateforme (dernier segment de l'URI), ou chaîne vide. */
export function typeProbleme(erreur: unknown): string {
  const corps = (erreur as { error?: { type?: unknown } } | null)?.error;
  return typeof corps?.type === 'string' ? corps.type.replace(/^.*\//, '') : '';
}
