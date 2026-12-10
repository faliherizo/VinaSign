import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { CONFIGURATION } from '@vinasign/commun';
import { Observable } from 'rxjs';
import { VueEnveloppe } from '../enveloppes/enveloppes.service';

/** Rôle d'un modèle : type de signataire et niveau d'authentification sont des codes de référentiel. */
export interface RoleModele {
  code: string;
  ordre: number;
  type: string;
  niveau: string | null;
}

/** Version d'un modèle rendue par GET /api/v1/templates (VS-062). */
export interface VueModele {
  id: string;
  version: number;
  nom: string;
  mode: string;
  roles: RoleModele[];
  champs: unknown[];
  creeLe: string;
}

export interface NouveauModele {
  nom: string;
  mode: string;
  roles: RoleModele[];
  champs: unknown[];
}

/** Personne qui tient un rôle du modèle dans l'enveloppe créée. */
export interface Personne {
  role: string;
  nom: string;
  courriel: string;
  langue: string;
}

export interface EnveloppeDuModele {
  externalReference: string;
  expiresAt: string;
  version: number;
  signataires: Personne[];
}

/** Appels de l'API des modèles, au nom de la personne connectée. */
@Injectable({ providedIn: 'root' })
export class ModelesService {
  private readonly http = inject(HttpClient);
  private readonly api = inject(CONFIGURATION).apiUrl + '/api/v1/templates';

  lister(): Observable<VueModele[]> {
    return this.http.get<VueModele[]>(this.api);
  }

  creer(modele: NouveauModele): Observable<VueModele> {
    return this.http.post<VueModele>(this.api, modele);
  }

  utiliser(id: string, enveloppe: EnveloppeDuModele, cleIdempotence: string): Observable<VueEnveloppe> {
    return this.http.post<VueEnveloppe>(`${this.api}/${id}/envelopes`, enveloppe,
      { headers: new HttpHeaders({ 'Idempotency-Key': cleIdempotence }) });
  }
}
