/**
 * Réponses des services de confiance pour chaque état des maquettes de la console (docs/maquettes/confiance, écrans 01
 * à 04). Elles ne remplacent que les routes /api/v1/platform/trust, relais vers un service mTLS absent du poste :
 * connexion, rôles (/api/v1/moi) et référentiels de la plateforme restent ceux du vrai serveur. Le parcours réel est
 * éprouvé par les scénarios serveur et ceux des services de confiance ; ici, l'écran, son accessibilité et sa mise en page.
 */
const LE = new Date(Date.now() - 4_000).toISOString()
const DEPUIS = new Date(Date.now() - 38_527_000).toISOString()

const etats = [
  ['emet', 'Émet des jetons', 'succes'], ['refuse', "Refuse d'émettre", 'erreur'], ['hors-ligne', 'Hors ligne', 'neutre'],
  ['en-service', 'En service', 'succes'], ['retenue', 'Retenue', 'succes'], ['injoignable', 'Injoignable', 'erreur'],
  ['sain', 'Sain', 'succes'], ['valide', 'Valide', 'succes'], ['revoque', 'Révoqué', 'erreur'], ['ecartee', 'Écartée', 'alerte'],
].map(([code, fr, tonalite]) => ({ code, libelles: { fr, en: fr }, attributs: { tonalite } }))

const motifs = [
  ['compromission-cle', 'Compromission de la clé', "La clé privée est, ou pourrait être, connue d'un tiers.", true, 1],
  ['changement-affiliation', "Changement d'affiliation", "Le titulaire a changé de nom ou d'organisation.", false, 3],
  ['remplace', 'Remplacé', 'Un nouveau certificat remplace celui-ci.', false, 4],
  ['cessation-activite', "Cessation d'activité", "L'organisation n'utilise plus ce certificat.", false, 5],
].map(([code, fr, d, exige, crl]) => ({ code, libelles: { fr, en: fr }, attributs: { codeCrl: crl, exigeDateCompromission: exige, descriptionFr: d, descriptionEn: d } }))

const types = [['revocation-confirmee', 'Révocation confirmée'], ['revocation-demandee', 'Révocation demandée'],
  ['certificat-emis', 'Certificat émis'], ['crl-publiee', 'CRL publiée']].map(([code, fr]) => ({ code, libelles: { fr, en: fr }, attributs: {} }))

function horloge(etat: string, decalageMs: number, retenues: number, depuis: string | null) {
  return { etat, decalageMs, borneErreurMs: 1.2, toleranceMs: 100, synchronisee: etat === 'emet', sourcesRetenues: retenues, sourcesTotal: 3,
    dernierReleve: LE, horsToleranceDepuis: depuis, p95Ms: etat === 'emet' ? 41 : null, demandesFenetre: 1200, fenetre: 'PT1H' }
}

function site(code: string, derive: boolean) {
  const sources = derive
    ? [['UTC(NRC) — CNRC', null, 'injoignable'], ['Source UTC 2', null, 'injoignable'], ['Source UTC 3', 142, 'ecartee']]
    : [['UTC(NRC) — CNRC', 0.21, 'retenue'], ['Source UTC 2', 0.44, 'retenue'], ['Source UTC 3', 0.63, 'retenue']]
  return {
    site: code, joignable: true, le: LE,
    horodatage: derive ? horloge('refuse', 142, 1, DEPUIS) : horloge('emet', code === 'a' ? 0.38 : -0.52, 3, null),
    sources: sources.map(([nom, ecartMs, etat]) => ({ nom, protocole: 'NTS', ecartMs, etat })),
    statut: { etat: 'sain', sondes: [{ autorite: 'signatures', service: 'ocsp', etat: 'sain', prochaineMiseAJour: null, le: LE }] },
    crl: [{ autorite: 'signatures', numero: 1284, publieeLe: LE, prochaine: new Date(Date.now() + 18_600_000).toISOString() },
      { autorite: 'infrastructure', numero: 312, publieeLe: LE, prochaine: new Date(Date.now() + 18_600_000).toISOString() }],
    autorites: [
      ['racine', 'CN=Racine VinaSign', 'Hors ligne (coffre)', '2046-12-18', null, 'hors-ligne'],
      ['signatures', 'CN=AC Signatures', 'HSM site A, partition 2', '2036-12-18', null, 'en-service'],
      ['infrastructure', 'CN=AC Infrastructure', 'HSM site A, partition 3', '2036-12-18', null, 'en-service'],
      ['tsa-b', 'CN=TSA site B', 'HSM site B, partition 4', '2032-12-18', '2027-12-18', 'en-service'],
    ].map(([c, sujet, emplacementCle, fin, usage, etat]) => ({ code: c, sujet, emplacementCle, fin: `${fin}T00:00:00Z`,
      usageJusquau: usage ? `${usage}T00:00:00Z` : null, etat })),
  }
}

/** Causes d'incident (référentiel cause-incident-confiance) : une clé renvoie à sa section du plan de compromission. */
const causes = [
  ['cle-unite-horodatage', "Compromission d'une clé d'unité d'horodatage", true, '3.2'],
  ['derive-horloge', "Dérive de l'horloge d'un site", false, ''],
  ['journal-rompu', 'Rupture du journal chaîné', false, ''],
].map(([code, fr, cle, procedure]) => ({ code, libelles: { fr, en: fr }, attributs: { concerneUneCle: cle, procedure,
  descriptionFr: cle ? 'Ouvre la procédure du plan de compromission.' : "Suivi par l'exploitation courante.", descriptionEn: '' } }))

function incident(cause: string, parMoi: boolean) {
  const cle = cause.startsWith('cle-')
  return { incident: { id: `0b6a2c1e-0000-4000-8000-${parMoi ? '000000000002' : '000000000001'}`, cause, concerneUneCle: cle, site: 'b',
    autorite: 'tsa-b', description: "Écart de 142 ms constaté sur le site B.", declarant: parMoi ? 'officier-b' : 'officier-a',
    ouvertLe: new Date(Date.now() - (parMoi ? 0 : 1_800_000)).toISOString(),
    procedure: cle ? { section: '3.2', adresse: 'https://exploitation.vinasign.ca/plan-compromission#procedure-3-2' } : null },
  declarantNom: parMoi ? 'M. Roy' : 'A. Tremblay', ouvertParMoi: parMoi }
}

const NUMERO = '4f2a910c7d13e855'
const certificat = { autorite: 'signatures', numero: NUMERO, profil: 'cachet-organisation', debut: '2026-03-02T00:00:00Z',
  fin: '2029-03-02T00:00:00Z', etat: 'valide', revoqueLe: null, motif: null, titulaire: 'CN=Clinique Rivière-Claire (cachet),O=Clinique Rivière-Claire' }

export const ID_REVOCATION = '7d1c3c2e-6a1b-4f0e-9a51-1f2b3c4d5e6f'

function revocation(etat: string) {
  const decidee = etat !== 'proposee'
  return { operation: { id: ID_REVOCATION, nature: 'revocation-certificat', objet: `certificat:signatures.${NUMERO}`,
    parametres: { autorite: 'signatures', numero: NUMERO, motif: 'compromission-cle', dateCompromission: new Date(Date.now() - 3_600_000).toISOString() },
    etat, proposeur: 'officier-a', proposeeLe: new Date(Date.now() - 600_000).toISOString(), expireLe: new Date(Date.now() + 86_000_000).toISOString(),
    decideur: decidee ? 'officier-b' : null, decideeLe: decidee ? new Date().toISOString() : null },
  proposeurNom: 'A. Tremblay', decideurNom: decidee ? 'M. Roy' : null, demandeeParMoi: false }
}

const journal = {
  page: { entrees: [
    ['revocation-confirmee', 'officier-b', `${NUMERO}`, '9c1e'], ['revocation-demandee', 'officier-a', `${NUMERO}`, '77d0'],
    ['certificat-emis', 'officier-b', 'Cachet Rivière-Claire', 'e5b2'], ['crl-publiee', 'systeme', 'AC Signatures n° 1 280', '41aa'],
  ].map(([operation, acteur, objet, debut], i) => ({ rang: 18412 - i, instant: new Date(Date.now() - i * 86_400_000).toISOString().replace(/\.\d+Z$/, 'Z'),
    operation, acteur, objet, details: {}, precedente: '0'.repeat(64), empreinte: debut + 'ab'.repeat(28) + '0d7e' })), suivant: 18408 },
  acteurs: { 'officier-a': 'A. Tremblay', 'officier-b': 'M. Roy', systeme: 'Système' },
}

const ANCRAGE = new Date(Date.now() - 3_600_000).toISOString().replace(/\.\d+Z$/, 'Z')

/**
 * Fichier d'export soumis à « Vérifier un export » : la forme d'un export signé (vinasign-journal-confiance/2) ; la
 * maquette ne le relit pas, le verdict vient de l'état demandé, comme les autres réponses des services de confiance.
 */
export const EXPORT_JOURNAL = JSON.stringify({ format: 'vinasign-journal-confiance/2', entrees: journal.page.entrees,
  ancrages: [{ rang: 18410, jeton: 'MIIB' }], sceau: { jeton: 'MIIC' } })

/** Verdict de la plateforme sur l'export soumis : intègre et scellé, ou altéré au rang 18410 (état « export-altere »). */
function verdictExport(etat: string) {
  const altere = etat === 'export-altere'
  return { format: 'vinasign-journal-confiance/2', verdict: altere ? 'rupture' : 'integre', entrees: 4, premierRang: 18409, dernierRang: 18412,
    rupture: altere ? 18410 : null, rangJetonInvalide: null, scelle: true, sceau: { valide: true, instant: ANCRAGE, motif: null },
    ancrages: [{ rang: 18410, valide: true, instant: ANCRAGE, motif: null }, { rang: 18412, valide: true, instant: ANCRAGE, motif: null }] }
}

/** Réponse de la maquette pour une route de la console ; undefined : route sans réponse de maquette (404). */
export function reponseMaquette(etat: string, methode: string, chemin: string): unknown {
  const routes: [RegExp, () => unknown][] = [
    [/^GET \/supervision$/, () => [site('a', false), site('b', etat === 'derive')]],
    [/^GET \/referentials\/etat-service-confiance$/, () => etats],
    [/^GET \/referentials\/motif-revocation$/, () => motifs],
    [/^GET \/referentials\/type-operation-confiance$/, () => types],
    [/^GET \/certificates\/.+$/, () => [certificat]],
    [/^GET \/revocations$/, () => etat === 'second-controle' ? [revocation('proposee')] : []],
    [/^POST \/revocations$/, () => ({ ...revocation('proposee'), demandeeParMoi: true })],
    [/^GET \/revocations\/[^/]+$/, () => revocation('proposee')],
    [/^POST \/revocations\/[^/]+\/confirmation$/, () => revocation('approuvee')],
    [/^POST \/revocations\/[^/]+\/rejection$/, () => revocation('rejetee')],
    [/^GET \/journal\/verification$/, () => ({ integre: true, entrees: 18412, rupture: null, tete: 'ab'.repeat(32), dernierAncrage: ANCRAGE })],
    [/^POST \/journal\/export\/verification$/, () => verdictExport(etat)],
    [/^GET \/journal$/, () => journal],
    [/^GET \/referentials\/cause-incident-confiance$/, () => causes],
    [/^GET \/incidents$/, () => etat === 'derive' ? [incident('derive-horloge', false)] : []],
    [/^POST \/incidents$/, () => incident('cle-unite-horodatage', true)],
  ]
  return routes.find(([motif]) => motif.test(`${methode} ${chemin}`))?.[1]()
}

export const ID_DEMANDE = '3f9d7a10-5b2c-4e8d-9a61-2c4b6d8e0f12'

/** Demande de cachet (écran 02) ; « meme-personne » : la personne connectée l'a saisie, le serveur lui refuse la décision. */
function demande(id: string, sujet: string, parMoi: boolean, jours: number) {
  return { id, sujet: `CN=${sujet},O=${sujet},C=CA`, demandeur: parMoi ? 'personnel:operateur-b' : 'personnel:operateur-a',
    demandeLe: new Date(Date.now() - jours * 86_400_000).toISOString(), autorite: 'signatures', profil: 'cachet-organisation',
    organisationVerifieeLe: new Date(Date.now() - (jours + 1) * 86_400_000).toISOString(), cleDansLeModule: true,
    demandeurNom: parMoi ? 'S. Gagnon' : 'A. Tremblay', demandeeParMoi: parMoi, peutDecider: !parMoi, raison: parMoi ? 'meme-personne' : null }
}

const motifsRefus = [['nom-non-conforme', 'Nom distinctif non conforme'], ['organisation-non-verifiee', 'Organisation non vérifiée']]
  .map(([code, fr]) => ({ code, libelles: { fr, en: fr } }))

/** Réponse de la maquette pour l'autorité d'enregistrement (/api/v1/platform/seal-requests) ; null : 204 sans corps. */
export function reponseDemandes(etat: string, methode: string, chemin: string): unknown {
  const parMoi = etat === 'meme-personne'
  const liste = [demande(ID_DEMANDE, 'Clinique Rivière-Claire', parMoi, 1), demande('5a1e', 'Ville de Lévis', false, 2),
    demande('6b2f', 'Centre Horizon', false, 3)]
  const routes: [RegExp, () => unknown][] = [
    [/^GET $/, () => liste],
    [/^GET \/refusal-reasons$/, () => motifsRefus],
    [/^GET \/[^/]+$/, () => liste[0]],
    [/^POST \/[^/]+\/(approval|refusal)$/, () => null],
  ]
  return routes.find(([motif]) => motif.test(`${methode} ${chemin}`))?.[1]()
}
