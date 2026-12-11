import { expect, test, type Locator, type Page, type Playwright } from '@playwright/test'
import { createHash } from 'crypto'
import { mkdirSync, readFileSync, writeFileSync } from 'fs'
import { dirname, join } from 'path'
import { fileURLToPath } from 'url'
import { cas } from '../outils/donnees'
import { executer, substituer, type Contexte } from '../outils/cas'
import { habiliterConfiance, ORIGINE_HOTE, utilisateurPlateforme } from '../outils/application'
import { Camera, installerCurseur, type AppelJournal, type Chapitre } from './camera'

/**
 * Démonstration filmée de VinaSign, de A à Z, en onze chapitres : de la vitrine à la console de la confiance. C'est un
 * test avant d'être un film : chaque geste est suivi d'une vérification, et la vidéo (outils/video.mjs) ne montre que ce
 * qui a été constaté, à vitesse réelle — gestes à cadence humaine (camera.ts), jamais accélérés au montage.
 * Données, textes affichés et narration : donnees/demonstration.json. Services de confiance : infra/demarrer-confiance.sh.
 *
 *   node outils/video.mjs voix && node outils/video.mjs tourner && node outils/video.mjs monter
 */
const ICI = dirname(fileURLToPath(import.meta.url))
const DONNEES = JSON.parse(readFileSync(join(ICI, '../donnees/demonstration.json'), 'utf8'))
const DUREES: Record<string, number> = process.env.DEMO_DUREES ? JSON.parse(readFileSync(process.env.DEMO_DUREES, 'utf8')) : {}
const SORTIE = join(ICI, '../test-results-demo')
const SIGNATAIRE = process.env.BDD_SIGNATAIRE_URL ?? `http://localhost:${process.env.VINASIGN_SIGNATAIRE_PORT ?? 4301}`
const CONSOLE = process.env.BDD_CONSOLE_URL ?? `http://localhost:${process.env.VINASIGN_CONSOLE_PORT ?? 4302}`
const BOITE = process.env.BDD_COURRIEL_WEB ?? `http://localhost:${process.env.VINASIGN_MAILPIT_PORT ?? 28025}`
const AUDIENCE = process.env.VINASIGN_PORTAIL_AUDIENCE ?? 'api://vinasign-bdd'

type Film = typeof DONNEES.film
type Scene = { page: Page; camera: Camera; ctx: Contexte; film: Film; playwright: Playwright; baseURL: string; chapitre: number
  /** Scellement du contrat, vérifié en arrière-plan dès la dernière signature (contexte propre : aucun écran n'attend). */
  scellement?: Promise<Contexte> }

const bouton = (p: Page | ReturnType<Page['frameLocator']>, nom: string | RegExp) =>
  p.getByRole('button', { name: typeof nom === 'string' ? new RegExp(`^\\s*${nom}`, 'i') : nom })
const lien = (p: Page, nom: string) => p.getByRole('link', { name: new RegExp(`^\\s*${nom}\\s*$`, 'i') })

async function jouer(s: Scene, nom: string): Promise<AppelJournal[]> {
  s.ctx.journal = []
  await executer(s.playwright, s.baseURL, cas[nom].profil!, nom, cas[nom], s.ctx)
  expect(s.ctx.ecarts, `écarts du cas ${nom}`).toEqual([])
  return s.ctx.journal.filter((a) => a.note)
}

async function chapitre(s: Scene): Promise<void> {
  const c = DONNEES.chapitres[s.chapitre] as Chapitre
  s.chapitre += 1
  await s.camera.carton(c, s.chapitre, DONNEES.chapitres.length)
}

/** Connexion par le fournisseur d'identité (bac à sable OIDC, connexion interactive) ; MFA attestée par « amr ». */
async function identifier(s: Scene, courriel: string, mfa: boolean): Promise<void> {
  const { page, camera } = s
  await camera.saisir(page.locator('input[name="username"]'), courriel)
  await page.locator('textarea[name="claims"]').fill(JSON.stringify({ email: courriel, email_verified: true,
    amr: mfa ? ['pwd', 'mfa'] : ['pwd'], aud: [AUDIENCE] }, null, 1))
  await camera.lire()
  await camera.cliquer(page.locator('input[type=submit]'))
  await expect(page.getByRole('button', { name: /Se déconnecter/i })).toBeVisible()
  await camera.lire()
}

async function connecterPortail(s: Scene, courriel: string, mfa: boolean): Promise<void> {
  await s.page.context().clearCookies()
  await s.camera.cliquer(bouton(s.page, 'Se connecter$').first())
  await identifier(s, courriel, mfa)
}

async function deconnecter(s: Scene): Promise<void> {
  await s.camera.cliquer(bouton(s.page, 'Se déconnecter'))
  await expect(bouton(s.page, 'Se connecter').first()).toBeVisible()
}

/**
 * Courriel reçu, montré comme le verrait le destinataire : ouvert dans la boîte du bac à sable, ou, quand l'écran en cours
 * ne doit pas être quitté (session du signataire en mémoire), son texte réel posé en calque. Rend la valeur cherchée.
 */
async function courriel(s: Scene, destinataire: string, motif: string, voix: string, dansLaPage = false): Promise<string> {
  const api = await s.playwright.request.newContext()
  const re = new RegExp(motif)
  for (let essai = 0; essai < 60; essai++) {
    const r = await api.get(`${BOITE}/api/v1/search?query=${encodeURIComponent(`to:${destinataire}`)}`)
    for (const m of ((await r.json()).messages ?? []).slice(0, 5)) {
      const message = await (await api.get(`${BOITE}/api/v1/message/${m.ID}`)).json()
      const trouve = (message.Text as string).match(re)
      if (!trouve) continue
      if (dansLaPage) {
        await s.camera.courriel(message.Subject, message.Text, voix)
      } else {
        await s.camera.aller(`${BOITE}/view/${m.ID}`)
        await s.camera.dire(voix)
      }
      return trouve[1]
    }
    await s.page.waitForTimeout(1000)
  }
  throw new Error(`Aucun courriel pour ${destinataire} correspondant à /${motif}/`)
}

/** Deux traits, comme une main : une écriture liée à boucles, puis un paraphe souligné. */
async function dessinerSignature(s: Scene, cadre: Locator): Promise<void> {
  await s.camera.montrer(cadre)
  const c = (await cadre.boundingBox())!
  const ecriture = Array.from({ length: 30 }, (_, k) => {
    const t = k / 29
    return [0.07 + 0.7 * t + 0.035 * Math.sin(2 * Math.PI * 6 * t), 0.5 - 0.22 * Math.cos(2 * Math.PI * 6 * t) * (0.6 + 0.4 * Math.sin(Math.PI * t))]
  })
  const paraphe = Array.from({ length: 8 }, (_, k) => [0.12 + 0.8 * (k / 7), 0.8 - 0.08 * Math.sin(Math.PI * (k / 7))])
  for (const trait of [ecriture, paraphe]) {
    await s.camera.glisser(c.x + c.width * trait[0][0], c.y + c.height * trait[0][1])
    await s.page.mouse.down()
    for (const [x, y] of trait.slice(1)) await s.page.mouse.move(c.x + c.width * x, c.y + c.height * y, { steps: 3 })
    await s.page.mouse.up()
  }
}

// ——— Chapitre 1 : vitrine, état du service, référentiels ———
async function decouvrir(s: Scene): Promise<void> {
  const { page, camera, film } = s
  await camera.aller('/')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  await chapitre(s)
  await camera.dire('vitrine')
  await camera.montrer(page.getByRole('heading', { name: /Comment ça marche/i }))
  await camera.dire('etapes')
  await camera.cliquer(lien(page, 'État du service'))
  await expect(page.getByRole('heading', { level: 1, name: /État du service/i })).toBeVisible()
  await camera.dire('etat')
  await camera.defiler(400)
  await camera.cliquer(lien(page, 'Référentiels'))
  await expect(page.getByRole('heading', { level: 1, name: /Référentiels/i })).toBeVisible()
  await camera.dire('referentiels')
  await camera.choisir(page.getByLabel(/^Langue$/i), film.langues.anglais)
  await expect(page.getByRole('heading', { level: 1, name: film.titreReferentielsAnglais })).toBeVisible()
  await camera.dire('langue')
  await camera.choisir(page.getByLabel(/^Language$/i), film.langues.francais)
  await expect(page.getByRole('heading', { level: 1, name: /Référentiels/i })).toBeVisible()
  await camera.lire()
}

// ——— Chapitre 2 : inscription en libre-service ———
async function inscrire(s: Scene): Promise<void> {
  const { page, camera, film } = s
  await chapitre(s)
  await camera.cliquer(lien(page, 'Créer une organisation').first())
  await camera.dire('inscription')
  await camera.saisir(page.getByLabel(/Nom de l'organisation/i), film.organisation)
  await camera.saisir(page.getByLabel(/Courriel professionnel/i), film.fondatrice.courriel)
  await camera.saisir(page.getByLabel(/Domaine de l'organisation/i), film.domaine)
  await camera.cliquer(bouton(page, 'Recevoir le lien de confirmation'))
  await expect(page.getByText(/un lien de confirmation vient d'y être envoyé/i)).toBeVisible()
  await camera.dire('inscriptionEnvoyee')
  const jeton = await courriel(s, film.fondatrice.courriel, film.motifs.inscription, 'courrielInscription')
  await camera.aller(`/inscription?jeton=${jeton}`)
  await expect(page.getByText(/Votre organisation est créée/i)).toBeVisible({ timeout: 30_000 })
  await camera.dire('confirmation')
}

// ——— Chapitre 3 : administration de l'organisation, avec MFA ———
async function administrer(s: Scene): Promise<void> {
  const { page, camera } = s
  await chapitre(s)
  await camera.dire('connexionMfa')
  await connecterPortail(s, s.film.fondatrice.courriel, true)
  await camera.cliquer(lien(page, 'Facturation'))
  await expect(page.getByRole('heading', { level: 1, name: /Facturation/i })).toBeVisible()
  await camera.dire('facturation')
  await camera.panneau(DONNEES.panneaux.utilisateurs, await jouer(s, 'demo.administration'), 'utilisateurs')
  await camera.panneau(DONNEES.panneaux.application, await jouer(s, 'demo.application'), 'application')
  await marque(s)
  await camera.cliquer(lien(page, "Clé de l'organisation"))
  await expect(page.getByText(/Aucune clé n'est retenue/i)).toBeVisible()
  await camera.viser(page.getByLabel(/Coffre de la clé/i))
  await camera.dire('cle')
  await camera.cliquer(lien(page, 'Fournisseur de confiance'))
  await expect(page.getByText(/Fournisseur en vigueur/i).first()).toBeVisible()
  await camera.dire('fournisseurs')
  await camera.cliquer(lien(page, 'Horodatage'))
  await expect(page.getByText(/Jetons émis/i)).toBeVisible()
  await camera.dire('horodatage')
  await camera.defiler(450)
  await camera.lire(true)
  await camera.dire('deconnexion')
  await deconnecter(s)
}

async function marque(s: Scene): Promise<void> {
  const { page, camera, film } = s
  await camera.cliquer(lien(page, 'Marque'))
  await expect(page.getByRole('heading', { level: 1, name: /Marque de l'organisation/i })).toBeVisible()
  await camera.dire('marque')
  await camera.saisir(page.getByLabel(/Nom affiché/i), film.marque.nom)
  await camera.saisir(page.getByLabel(/Couleur des actions/i), film.marque.couleurRefusee)
  await camera.saisir(page.getByLabel(/Sous-domaine/i), film.marque.sousDomaine)
  await camera.cliquer(bouton(page, 'Enregistrer la marque'))
  await expect(page.getByText(/Contraste avec le texte blanc insuffisant/i).first()).toBeVisible()
  await camera.dire('marqueRefusee')
  await camera.saisir(page.getByLabel(/Couleur des actions/i), film.marque.couleur)
  await camera.cliquer(bouton(page, 'Enregistrer la marque'))
  await expect(page.getByText(/Marque enregistrée/i)).toBeVisible()
  await camera.dire('marqueEnregistree')
}

// ——— Chapitre 4 : modèles ———
async function modeles(s: Scene): Promise<void> {
  const { page, camera, film } = s
  const m = film.modele
  await chapitre(s)
  await camera.dire('connexionPreparatrice')
  await connecterPortail(s, film.preparatrice.courriel, false)
  await camera.cliquer(lien(page, 'Modèles'))
  await expect(page.getByText(/Aucun modèle pour l'instant/i)).toBeVisible()
  await camera.dire('modeles')
  await camera.saisir(page.getByLabel(/Nom du modèle/i), m.nom)
  await camera.choisir(page.getByLabel(/Mode de l'enveloppe/i), m.mode)
  await camera.saisir(page.getByLabel(/Code du rôle/i), m.role)
  await camera.choisir(page.getByLabel(/Type de signataire/i), m.type)
  await camera.choisir(page.getByLabel(/Niveau d'authentification/i), m.niveau)
  await camera.dire('modeleSaisie')
  await camera.cliquer(bouton(page, 'Enregistrer le modèle'))
  await expect(page.getByText(/Modèle enregistré/i)).toBeVisible()
  await camera.dire('modeleEnregistre')
  const utiliser = new RegExp(`Créer une enveloppe avec ${m.nom}`, 'i')
  await camera.cliquer(page.getByRole('button', { name: utiliser }).or(page.getByRole('link', { name: utiliser })))
  await camera.dire('modeleEnveloppe')
  await camera.saisir(page.getByLabel(/^Référence/i), m.reference)
  await page.getByLabel(/Date limite de signature/i).fill(s.ctx.variables.dansUnMois as string)
  await page.getByLabel(/Document à signer/i).setInputFiles(join(ICI, '../donnees', m.document))
  await camera.saisir(page.getByLabel(/Nom complet/i), m.signataire.nom)
  await camera.saisir(page.getByLabel(/^Courriel/i), m.signataire.courriel)
  await camera.cliquer(bouton(page, "Créer l'enveloppe"))
  await expect(page.getByText('Page 1 / 1')).toBeVisible({ timeout: 90_000 })
  await camera.dire('modeleEnvoi')
  await camera.cliquer(bouton(page, 'Envoyer pour signature'))
  await expect(page.getByText(m.reference)).toBeVisible()
  await camera.lire()
}

// ——— Chapitre 5 : préparation du contrat (Word converti, ordre, zones) ———
async function preparer(s: Scene): Promise<void> {
  const { page, camera, film } = s
  await chapitre(s)
  await camera.cliquer(page.getByRole('link', { name: /Nouvelle enveloppe/i }))
  await camera.dire('nouvelle')
  await camera.saisir(page.getByLabel(/^Référence/i), film.reference)
  await page.getByLabel(/Date limite/i).fill(s.ctx.variables.dansUnMois as string)
  await page.getByLabel(/Document à signer/i).setInputFiles(join(ICI, '../donnees', film.document))
  await camera.lire()
  await camera.dire('signataires')
  await camera.viser(page.getByLabel(/Faire signer dans l'ordre/i))
  await expect(page.getByLabel(/Faire signer dans l'ordre/i)).toBeChecked()
  const rangees = page.locator('.signataire')
  for (const [i, sig] of film.signataires.entries()) {
    if (i > 0) await camera.cliquer(bouton(page, 'Ajouter un signataire'))
    await camera.saisir(rangees.nth(i).getByLabel(/Nom complet/i), sig.nom)
    await camera.saisir(rangees.nth(i).getByLabel(/Courriel/i), sig.courriel)
  }
  await camera.cliquer(bouton(page, 'Placer les signatures sur le document'))
  await expect(page.getByText('Page 2 / 2')).toBeVisible({ timeout: 90_000 })
  await camera.dire('conversion')
  await camera.dire('zones')
  for (const z of film.zones) await placerZone(s, z)
  await expect(page.getByText(`${film.zones.length} zone(s) placée(s)`)).toBeVisible()
  await camera.dire('envoi')
  await camera.cliquer(bouton(page, 'Envoyer pour signature'))
  await expect(page.getByText(film.reference)).toBeVisible()
  await camera.dire('liste')
}

type Zone = { signataire: string; type: string; page: number; x: number; y: number }

async function placerZone(s: Scene, z: Zone): Promise<void> {
  const { page, camera } = s
  await camera.choisir(page.getByLabel(/Signataire de la zone/i), z.signataire)
  await camera.choisir(page.getByLabel(/Type de zone/i), z.type)
  const surface = page.locator('.surface').nth(z.page - 1)
  // La page est dessinée de façon asynchrone (PDF.js) : on attend sa vraie hauteur (format Lettre) avant de viser.
  await surface.scrollIntoViewIfNeeded()
  await expect.poll(async () => (await surface.boundingBox())?.height ?? 0, { timeout: 30_000 }).toBeGreaterThan(500)
  const avant = (await surface.boundingBox())!
  await page.evaluate((dy) => window.scrollBy({ top: dy, behavior: 'smooth' }), avant.y + avant.height * z.y - 360)
  await page.waitForTimeout(1000)
  const b = (await surface.boundingBox())!
  await camera.glisser(b.x + b.width * z.x, b.y + b.height * z.y)
  await page.mouse.click(b.x + b.width * z.x, b.y + b.height * z.y)
  await expect(page.getByRole('button', { name: new RegExp(`${z.type} — ${z.signataire}`) }).first()).toBeVisible()
  await camera.lire()
}

// ——— Chapitre 6 : signataires ———
async function ouvrirInvitation(s: Scene, destinataire: string, voix: string): Promise<void> {
  const { page, camera } = s
  const jeton = await courriel(s, destinataire, s.film.motifs.lien, voix)
  await camera.aller(`${SIGNATAIRE}/s/${jeton}`)
  await camera.cocher(page.getByRole('checkbox', { name: /J'ai lu et j'accepte/i }))
}

async function signer(s: Scene): Promise<void> {
  const { page, camera, film } = s
  await chapitre(s)
  await ouvrirInvitation(s, film.signataires[0].courriel, 'invitation')
  await camera.dire('consentement')
  await camera.cliquer(bouton(page, 'Continuer$'))
  await expect(page.getByText(/Page 2 \/ 2/)).toBeVisible({ timeout: 60_000 })
  await camera.dire('lecture')
  await camera.defiler(900)
  await camera.defiler(900)
  await camera.cliquer(page.getByRole('radio', { name: /Dessiner/i }))
  await camera.dire('dessin')
  await dessinerSignature(s, page.getByRole('img', { name: /Cadre de signature/i }))
  await camera.cliquer(bouton(page, 'Signer le document'))
  await expect(page.getByText(/Merci, votre signature est enregistrée/i)).toBeVisible()
  await camera.lire()
  await ouvrirInvitation(s, film.signataires[1].courriel, 'second')
  await camera.cliquer(bouton(page, 'Continuer$'))
  await expect(page.getByText(/Page 2 \/ 2/)).toBeVisible({ timeout: 60_000 })
  await camera.defiler(900)
  await camera.cliquer(page.getByRole('radio', { name: /Taper mon nom/i }))
  await camera.saisir(page.getByLabel(/Votre nom complet/i), film.signataires[1].nom)
  await camera.cliquer(bouton(page, 'Signer le document'))
  await expect(page.getByText(/Merci, votre signature est enregistrée/i)).toBeVisible()
  s.scellement = verifierScellement(s)
  s.scellement.catch(() => undefined) // l'échec éventuel est relevé au chapitre 7
  await camera.lire()
  await signerAvecCode(s)
  await signerIntegre(s)
}

async function signerAvecCode(s: Scene): Promise<void> {
  const { page, camera, film } = s
  const noe = film.modele.signataire
  await ouvrirInvitation(s, noe.courriel, 'identite')
  await camera.cliquer(bouton(page, 'Continuer$'))
  await expect(page.getByRole('heading', { name: /Vérifier votre identité/i })).toBeVisible()
  await camera.lire()
  await camera.cliquer(bouton(page, 'Recevoir un code'))
  await expect(page.getByLabel(/Code reçu/i)).toBeVisible()
  const code = await courriel(s, noe.courriel, film.motifs.code, 'code', true)
  await camera.saisir(page.getByLabel(/Code reçu/i), code)
  await camera.cliquer(bouton(page, 'Vérifier le code'))
  const plusTard = bouton(page, 'Plus tard')
  await expect(plusTard.or(page.getByText(/Page 1 \/ 1/))).toBeVisible({ timeout: 30_000 })
  if (await plusTard.isVisible()) await camera.cliquer(plusTard)
  await expect(page.getByText(/Page 1 \/ 1/)).toBeVisible({ timeout: 60_000 })
  await camera.dire('identiteSignee')
  await camera.cliquer(page.getByRole('radio', { name: /Taper mon nom/i }))
  await camera.saisir(page.getByLabel(/Votre nom complet/i), noe.nom)
  await camera.cliquer(bouton(page, 'Signer le document'))
  await expect(page.getByText(/Merci, votre signature est enregistrée/i)).toBeVisible()
  await camera.lire()
}

/** Page de l'application cliente, servie sur l'origine qu'elle a déclarée ; elle intègre la session comme @vinasign/embed. */
function pageHote(url: string, i: Film['integration']): string {
  const origine = new URL(url).origin
  return `<!doctype html><html lang="fr"><head><meta charset="utf-8"><title>${i.titrePage}</title></head>
<body style="margin:0;font-family:Arial,Helvetica,sans-serif;background:#f4f6f8">
<header style="background:#2b3a4a;color:#fff;padding:14px 32px;font-size:20px;font-weight:bold">${i.titrePage}</header>
<main style="padding:16px 32px"><h1 style="font-size:22px;margin:0 0 8px">${i.dossier}</h1>
<p style="margin:0 0 8px">${i.avis} : <span id="avis" aria-live="polite"></span></p><div id="conteneur"></div></main>
<script>
  const iframe = document.createElement('iframe');
  iframe.src = ${JSON.stringify(url)}; iframe.title = 'Signer le document'; iframe.referrerPolicy = 'origin';
  iframe.style.cssText = 'width:100%;height:1500px;border:1px solid #c8d0d8;background:#fff';
  const recus = [];
  addEventListener('message', (e) => {
    if (e.origin !== ${JSON.stringify(origine)} || e.source !== iframe.contentWindow || e.data?.source !== 'vinasign') return;
    recus.push(e.data.avis); document.getElementById('avis').textContent = recus.join(', ');
  });
  document.getElementById('conteneur').append(iframe);
</script></body></html>`
}

async function signerIntegre(s: Scene): Promise<void> {
  const { page, camera, film } = s
  const i = film.integration
  s.ctx.fichiers = { ...s.ctx.fichiers, registre: readFileSync(join(ICI, '../donnees', i.document)) }
  await camera.panneau(DONNEES.panneaux.integration, await jouer(s, 'demo.integration'), 'integration')
  await page.route(`${ORIGINE_HOTE}/**`, (r) => r.fulfill({ contentType: 'text/html', body: pageHote(String(s.ctx.variables.integration), i) }))
  // Chrome (Local Network Access) refuse à une page publique d'intégrer une adresse locale sans permission.
  await page.context().grantPermissions(['local-network-access'], { origin: ORIGINE_HOTE })
  await camera.aller(`${ORIGINE_HOTE}/contrats/CS-2026-0142`)
  const cadre = page.frameLocator('iframe[title="Signer le document"]')
  await camera.cocher(cadre.getByRole('checkbox', { name: /J'ai lu et j'accepte/i }))
  await camera.cliquer(bouton(cadre, /Continuer/i))
  await expect(page.locator('#avis')).toContainText(i.avisAttendus[0])
  await camera.saisir(cadre.getByLabel(/Titre du poste/i), i.poste)
  await camera.cliquer(cadre.getByRole('radio', { name: /Taper mon nom/i }))
  await camera.saisir(cadre.getByLabel(/Votre nom complet/i), i.nom)
  await camera.cliquer(bouton(cadre, /Signer le document/i))
  await expect(cadre.getByText(/Merci, votre signature est enregistrée/i)).toBeVisible()
  await expect(page.locator('#avis')).toHaveText(i.avisAttendus.join(', '))
  await camera.montrer(page.locator('#avis'))
  await camera.dire('integrationSignee')
}

async function verifierScellement(s: Scene): Promise<Contexte> {
  const ctx: Contexte = { variables: s.ctx.variables, ecarts: [], garderTrousseau: true }
  await executer(s.playwright, s.baseURL, cas['demo.scelle'].profil!, 'demo.scelle', cas['demo.scelle'], ctx)
  return ctx
}

// ——— Chapitre 7 : suivi et document final ———
async function documentFinal(s: Scene): Promise<void> {
  const { page, camera, film } = s
  await chapitre(s)
  const scelle = await s.scellement!
  expect(scelle.ecarts, 'écarts du cas demo.scelle').toEqual([])
  s.ctx.fichiers = { ...s.ctx.fichiers, final: scelle.fichiers!.final }
  await jouer(s, 'demo.integration-terminee')
  await camera.dire('scellement')
  await camera.aller('/')
  await connecterPortail(s, film.preparatrice.courriel, false)
  await camera.cliquer(lien(page, 'Enveloppes'))
  await expect(page.getByText(/enveloppe\(s\) affichée\(s\)/i)).toBeVisible()
  await camera.dire('suivi')
  await camera.cliquer(page.getByRole('link', { name: film.reference }))
  await expect(page.getByText('Document final signé et scellé')).toBeVisible({ timeout: 60_000 })
  await expect(page.getByText('Page 2 / 2')).toBeVisible({ timeout: 60_000 })
  await camera.montrer(page.locator('.surface').nth(0))
  await camera.lire()
  await camera.montrer(page.locator('.surface').nth(1))
  await camera.dire('resultat')
  await camera.viser(page.getByRole('link', { name: /Télécharger le PDF/i }))
  await camera.lire()
}

// ——— Chapitre 8 : vérification publique et ancres ———
async function verifier(s: Scene): Promise<void> {
  const { page, camera } = s
  await chapitre(s)
  await deconnecter(s)
  const fichier = join(SORTIE, 'contrat-final.pdf')
  writeFileSync(fichier, s.ctx.fichiers!.final)
  await camera.cliquer(lien(page, 'Vérifier un document'))
  await expect(page.getByRole('heading', { level: 1, name: /Vérifier un document signé/i })).toBeVisible()
  await camera.dire('verifier')
  await camera.viser(page.getByText(/Choisir un fichier PDF/i).first())
  await page.getByLabel(/Choisir un fichier PDF/i).setInputFiles(fichier)
  // Verdict réel du bac à sable : intact, cachet et horodatage d'une autorité de démonstration hors des ancres de Vina.
  await expect(page.getByText(s.film.verdict)).toBeVisible({ timeout: 60_000 })
  await camera.lire(true)
  await camera.cliquer(page.getByText(/Rapport technique/i).first())
  await camera.dire('verdict')
  await camera.defiler(500)
  await camera.lire(true)
  await camera.cliquer(lien(page, 'Ancres de confiance'))
  await expect(page.getByRole('heading', { level: 1, name: /Ancres de confiance VinaSign/i })).toBeVisible()
  await expect(page.getByRole('heading', { name: /Certificats des autorités de certification/i })).toBeVisible()
  await camera.dire('ancres')
  for (let k = 0; k < 3; k++) await camera.defiler(500)
  await camera.lire(true)
}

// ——— Chapitre 9 : opérateur d'enregistrement ———
async function enregistrer(s: Scene): Promise<void> {
  const { page, camera, film } = s
  await chapitre(s)
  await utilisateurPlateforme('operateur-enregistrement', film.operateur)
  await camera.aller('/')
  await camera.dire('operateur')
  await connecterPortail(s, film.operateur, true)
  await camera.cliquer(lien(page, 'Demandes de cachet'))
  const demande = page.locator('li.vs-carte').filter({ hasText: film.organisation }).first()
  await expect(demande).toBeVisible({ timeout: 90_000 })
  await camera.montrer(demande)
  await camera.dire('cachets')
  await camera.cliquer(demande.getByRole('button', { name: /^Approuver$/i }))
  await expect(page.getByText(/Cachet approuvé/i)).toBeVisible()
  await camera.dire('cachetApprouve')
  await deconnecter(s)
}

// ——— Chapitre 10 : console de la confiance ———
async function connecterConsole(s: Scene, courrielOfficier: string): Promise<void> {
  await s.page.context().clearCookies()
  await s.camera.aller(`${CONSOLE}/connexion`)
  await s.camera.cliquer(s.page.getByRole('main').getByRole('button', { name: /^Se connecter$/i }))
  await identifier(s, courrielOfficier, true)
}

async function menuConsole(s: Scene, nom: string): Promise<void> {
  await s.camera.cliquer(s.page.getByRole('navigation').getByRole('link', { name: new RegExp(`^${nom}$`, 'i') }))
  await expect(s.page.locator('main h1')).toBeVisible()
}

async function consoleConfiance(s: Scene): Promise<void> {
  const { page, camera, film } = s
  await chapitre(s)
  for (const o of film.officiers) {
    await utilisateurPlateforme('officier-securite', o)
    await habiliterConfiance(o, 'officier-securite')
  }
  await camera.dire('console')
  await connecterConsole(s, film.officiers[0])
  await menuConsole(s, 'Supervision')
  await expect(page.getByText(/VinaSign Time — site/i).first()).toBeVisible({ timeout: 30_000 })
  await expect(page.getByText(/Émet des jetons/i).first()).toBeVisible()
  await camera.dire('supervision')
  await camera.defiler(450)
  await camera.lire(true)
  await jouer(s, 'demo.certificat')
  await menuConsole(s, 'Journal')
  await expect(page.getByText(/Chaîne intègre/i)).toBeVisible()
  await camera.montrer(page.getByText(`certificat:${s.ctx.variables.serie}`).first())
  await camera.dire('journal')
  await revoquer(s)
}

async function revoquer(s: Scene): Promise<void> {
  const { page, camera, film } = s
  await menuConsole(s, 'Révocations')
  await camera.dire('revocation')
  await camera.saisir(page.getByLabel(/Numéro de série/i), String(s.ctx.variables.serie))
  await camera.cliquer(bouton(page, 'Rechercher le certificat'))
  await expect(page.getByRole('heading', { name: /Certificat trouvé/i })).toBeVisible()
  await camera.lire(true)
  await camera.cliquer(page.getByRole('radio', { name: film.motifRevocation }))
  await camera.dire('revocationMotif')
  await camera.cliquer(bouton(page, 'Demander la révocation'))
  await expect(page.getByText(/Vous avez demandé cette révocation/i)).toBeVisible()
  await camera.dire('revocationAttente')
  await deconnecter(s)
  await camera.dire('secondOfficier')
  await connecterConsole(s, film.officiers[1])
  await menuConsole(s, 'Révocations')
  await camera.cliquer(page.getByRole('link', { name: /Relire et décider/i }).first())
  await expect(page.getByRole('button', { name: /Confirmer la révocation/i })).toBeVisible()
  await camera.lire(true)
  await camera.cliquer(bouton(page, 'Confirmer la révocation'))
  await expect(page.getByText(/Révocation confirmée par/i)).toBeVisible()
  await camera.dire('revocationConfirmee')
  await menuConsole(s, 'Journal')
  await expect(page.getByText(/Chaîne intègre/i)).toBeVisible()
  await camera.dire('journalFin')
  await deconnecter(s)
}

// ——— Chapitre 11 : intégration ———
async function integrer(s: Scene): Promise<void> {
  const { page, camera, film } = s
  await chapitre(s)
  s.ctx.variables.empreinteFinal = createHash('sha256').update(s.ctx.fichiers!.final).digest('hex')
  const appels = await jouer(s, 'demo.webhooks')
  await camera.aller('/')
  await camera.panneau(DONNEES.panneaux.webhooks, appels.slice(0, -1), 'webhooks')
  await camera.panneau(DONNEES.panneaux.webhooks, appels.slice(-1), 'horodatageApi')
  await connecterPortail(s, film.fondatrice.courriel, true)
  await camera.cliquer(lien(page, 'Horodatage'))
  await expect(page.getByText(/Jetons émis/i)).toBeVisible()
  await camera.montrer(page.getByText(/Consommation par application/i))
  await expect(page.getByRole('rowheader', { name: /Registre des contrats/i })).toBeVisible()
  await camera.dire('horodatageConsommation')
  await camera.dire('fin')
}

test('Démonstration — VinaSign de A à Z', async ({ page, playwright, baseURL }) => {
  // Origine de la chronologie : la création de la page, instant où commence l'enregistrement vidéo (et non le début du
  // corps du test, plus tardif) ; sans cela, la narration serait posée en avance sur l'image.
  const debut = Math.round(await page.evaluate(() => performance.timeOrigin))
  await installerCurseur(page.context())
  const unique = Date.now().toString(36)
  const ctx: Contexte = { ecarts: [], garderTrousseau: true, variables: { unique, UNIQUE: unique.toUpperCase(), hote: ORIGINE_HOTE,
    dansUnMois: new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10) } }
  const film = substituer(DONNEES.film, ctx.variables) as Film
  const camera = new Camera(page, debut, DUREES, DONNEES.narration)
  const s: Scene = { page, camera, ctx, film, playwright, baseURL: baseURL!, chapitre: 0 }

  for (const etape of [decouvrir, inscrire, administrer, modeles, preparer, signer, documentFinal, verifier, enregistrer, consoleConfiance, integrer]) {
    await etape(s)
  }

  mkdirSync(SORTIE, { recursive: true })
  writeFileSync(join(SORTIE, 'demonstration.json'), JSON.stringify({ titre: DONNEES.film.titre, chronologie: camera.chronologie,
    murale: Date.now() - debut, video: join(test.info().outputDir, 'video.webm') }, null, 1))
})
