import { HttpTestingController } from '@angular/common/http/testing';
import { Type } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CONFIGURATION_TEST, fournisseursDeTest } from '../../commun/src/test-outils';
import { CertificatEmis, DemandeCachet, IncidentConfiance, IncidentSuivi, RevocationSuivie, SupervisionSite, ValeurConfiance } from './app/console.api';

/** Jeux d'essai de la console : formes rendues par /api/v1/platform/trust, valeurs de la maquette. */
export const CONSOLE = `${CONFIGURATION_TEST.apiUrl}/api/v1/platform/trust`;

export const ETATS: ValeurConfiance[] = [
  { code: 'emet', libelles: { fr: 'Émet des jetons', en: 'Issuing tokens' }, attributs: { tonalite: 'succes' } },
  { code: 'refuse', libelles: { fr: "Refuse d'émettre" }, attributs: { tonalite: 'erreur' } },
  { code: 'hors-ligne', libelles: { fr: 'Hors ligne' }, attributs: { tonalite: 'neutre' } },
  { code: 'en-service', libelles: { fr: 'En service' }, attributs: { tonalite: 'succes' } },
  { code: 'retenue', libelles: { fr: 'Retenue' }, attributs: { tonalite: 'succes' } },
  { code: 'injoignable', libelles: { fr: 'Injoignable' }, attributs: { tonalite: 'erreur' } },
  { code: 'ecartee', libelles: { fr: 'Écartée' }, attributs: { tonalite: 'alerte' } },
  { code: 'sain', libelles: { fr: 'Sain' }, attributs: { tonalite: 'succes' } },
  { code: 'valide', libelles: { fr: 'Valide' }, attributs: { tonalite: 'succes' } },
  { code: 'revoque', libelles: { fr: 'Révoqué' }, attributs: { tonalite: 'erreur' } },
];

export const MOTIFS: ValeurConfiance[] = [
  { code: 'compromission-cle', libelles: { fr: 'Compromission de la clé', en: 'Key compromise' },
    attributs: { codeCrl: 1, exigeDateCompromission: true, descriptionFr: "La clé privée est, ou pourrait être, connue d'un tiers.", descriptionEn: 'The private key is known.' } },
  { code: 'remplace', libelles: { fr: 'Remplacé' }, attributs: { codeCrl: 4, exigeDateCompromission: false, descriptionFr: 'Un nouveau certificat remplace celui-ci.' } },
];

export function siteA(horodatage: Partial<NonNullable<SupervisionSite['horodatage']>> = {}): SupervisionSite {
  return {
    site: 'a', joignable: true, le: '2027-03-10T10:42:00Z',
    horodatage: { etat: 'emet', decalageMs: 0.38, borneErreurMs: 1.2, toleranceMs: 100, synchronisee: true, sourcesRetenues: 3, sourcesTotal: 3,
      dernierReleve: '2027-03-10T10:41:58Z', horsToleranceDepuis: null, p95Ms: 41, demandesFenetre: 1200, fenetre: 'PT1H', ...horodatage },
    sources: [{ nom: 'UTC(NRC) — CNRC', protocole: 'NTS', ecartMs: 0.21, etat: 'retenue' }, { nom: 'Source UTC 3', protocole: 'NTS', ecartMs: null, etat: 'ecartee' }],
    statut: { etat: 'sain', sondes: [{ autorite: 'signatures', service: 'ocsp', etat: 'sain', prochaineMiseAJour: null, le: '2027-03-10T10:41:51Z' },
      { autorite: 'racine', service: 'crl', etat: 'sain', prochaineMiseAJour: null, le: null }] },
    crl: [{ autorite: 'signatures', numero: 1284, publieeLe: '2027-03-10T05:00:00Z', prochaine: '2027-03-10T15:52:00Z' },
      { autorite: 'racine', numero: 4, publieeLe: '2026-12-01T00:00:00Z', prochaine: null }],
    autorites: [
      { code: 'racine', sujet: 'CN=Racine VinaSign,O=Vina IT Solution,C=CA', emplacementCle: 'Hors ligne (coffre)', fin: '2046-12-18T00:00:00Z', usageJusquau: null, etat: 'hors-ligne' },
      { code: 'tsa-b', sujet: 'O=Vina', emplacementCle: 'HSM site B, partition 4', fin: '2032-12-18T00:00:00Z', usageJusquau: '2027-12-18T00:00:00Z', etat: 'en-service' }],
  };
}

export function siteB(etat = 'emet', horsToleranceDepuis: string | null = null): SupervisionSite {
  const a = siteA({ etat, decalageMs: etat === 'emet' ? -0.52 : 142, horsToleranceDepuis, sourcesRetenues: 1 });
  return { ...a, site: 'b', statut: null, autorites: [] };
}

export function injoignable(site: string): SupervisionSite {
  return { site, joignable: false, le: '2027-03-10T10:42:07Z', horodatage: null, sources: [], statut: null, crl: [], autorites: [] };
}

export const CERTIFICAT: CertificatEmis = { autorite: 'signatures', numero: '4f2a910c7d13e855', profil: 'cachet-organisation',
  debut: '2027-03-02T00:00:00Z', fin: '2030-03-02T00:00:00Z', etat: 'valide', revoqueLe: null, motif: null, titulaire: 'CN=Clinique Rivière-Claire,O=Clinique' };

export function suivie(etat: string, parMoi: boolean, parametres: Record<string, string> = { autorite: 'signatures', numero: '4f2a910c7d13e855', motif: 'compromission-cle' }): RevocationSuivie {
  return { operation: { id: 'r1', nature: 'revocation-certificat', objet: 'certificat:signatures.4f2a910c7d13e855', parametres, etat,
    proposeur: 'officier-a', proposeeLe: '2027-03-10T09:31:00Z', expireLe: '2027-03-11T09:31:00Z',
    decideur: etat === 'proposee' ? null : 'officier-b', decideeLe: etat === 'proposee' ? null : '2027-03-10T14:31:02Z' },
    proposeurNom: parMoi ? 'Moi' : 'A. Tremblay', decideurNom: etat === 'proposee' ? null : 'M. Roy', demandeeParMoi: parMoi };
}

export const CAUSES_INCIDENT: ValeurConfiance[] = [
  { code: 'cle-racine', libelles: { fr: 'Clé de la racine' }, attributs: { concerneUneCle: true, procedure: '3.5', descriptionFr: 'La clé de la racine est compromise.' } },
  { code: 'derive-horloge', libelles: { fr: "Dérive d'horloge" }, attributs: { concerneUneCle: false, procedure: '' } },
  { code: 'autre', libelles: {}, attributs: { concerneUneCle: false } },
];

/** Incident ouvert ; une cause « autre » ne précise ni site ni autorité. */
export function incident(cause: string, parMoi: boolean, procedure: IncidentConfiance['procedure'] = null, nomInconnu = false): IncidentSuivi {
  const perimetre = cause === 'autre' ? {} : { site: 'a', autorite: 'racine' };
  return { incident: { id: `i-${cause}-${Math.random().toString(36).slice(2)}`, cause, concerneUneCle: procedure !== null, ...perimetre,
    description: 'Constat', declarant: 'officier-a', ouvertLe: '2027-03-10T09:31:00Z', procedure },
  declarantNom: nomInconnu ? null : 'A. Tremblay', ouvertParMoi: parMoi };
}

export const SEAL_REQUESTS = `${CONFIGURATION_TEST.apiUrl}/api/v1/platform/seal-requests`;

export function demandeCachet(parMoi = false, autres: Partial<DemandeCachet> = {}): DemandeCachet {
  return { id: 'd1', sujet: 'CN=Clinique Rivière-Claire,O=Clinique Rivière-Claire,C=CA', demandeur: 'personnel:operateur-a',
    demandeLe: '2027-03-02T14:00:00Z', autorite: 'signatures', profil: 'cachet-organisation', organisationVerifieeLe: '2027-03-01T10:00:00Z',
    cleDansLeModule: true, demandeurNom: 'A. Tremblay', demandeeParMoi: parMoi, peutDecider: !parMoi, raison: parMoi ? 'meme-personne' : null, ...autres };
}

/** Écran monté avec ses fournisseurs de test ; les textes de l'interface sont rendus par leur clé. */
export function monter<T>(composant: Type<T>, entrees: Record<string, unknown> = {}): { f: ComponentFixture<T>; el: HTMLElement; http: HttpTestingController } {
  spyOnProperty(navigator, 'language', 'get').and.returnValue('fr-CA');
  TestBed.configureTestingModule({ imports: [composant], providers: [...fournisseursDeTest(), provideRouter([])] });
  const f = TestBed.createComponent(composant);
  for (const [nom, valeur] of Object.entries(entrees)) {
    f.componentRef.setInput(nom, valeur);
  }
  const http = TestBed.inject(HttpTestingController);
  f.detectChanges();
  http.expectOne('i18n/fr.json').flush({});
  return { f, el: f.nativeElement as HTMLElement, http };
}

export function texte(el: Element | null): string {
  return (el as HTMLElement).innerText.replace(/\s+/g, ' ').trim();
}
