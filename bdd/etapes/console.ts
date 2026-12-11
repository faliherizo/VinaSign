import { expect } from '@playwright/test'
import { Given, Then, When } from './fixtures'
import { substituer } from '../outils/cas'
import { EXPORT_JOURNAL, ID_DEMANDE, ID_REVOCATION, reponseDemandes, reponseMaquette } from '../outils/console-maquettes'

/** Console de la confiance (VS-ADR-016) : son origine propre, tirée de l'environnement. */
export const CONSOLE = process.env.BDD_CONSOLE_URL ?? `http://localhost:${process.env.VINASIGN_CONSOLE_PORT ?? 4302}`

/** Seules les routes de la console vers les services de confiance reçoivent la réponse de la maquette. */
Given('les services de confiance répondent comme la maquette {string}', async ({ page }, etat: string) => {
  await page.route('**/api/v1/platform/trust/**', async (route) => {
    const url = new URL(route.request().url())
    const chemin = url.pathname.replace(/^.*\/api\/v1\/platform\/trust/, '')
    const corps = reponseMaquette(etat, route.request().method(), chemin)
    if (corps === undefined) {
      await route.fulfill({ status: 404, contentType: 'application/problem+json', body: JSON.stringify({ type: 'confiance-introuvable' }) })
    } else {
      const creation = route.request().method() === 'POST' && (chemin === '/revocations' || chemin === '/incidents')
      await route.fulfill({ status: creation ? 201 : 200, json: corps })
    }
  })
  await page.route('**/api/v1/platform/seal-requests**', async (route) => {
    const chemin = new URL(route.request().url()).pathname.replace(/^.*\/api\/v1\/platform\/seal-requests/, '')
    const corps = reponseDemandes(etat, route.request().method(), chemin)
    if (corps === undefined) {
      await route.fulfill({ status: 404, contentType: 'application/problem+json', body: JSON.stringify({ type: 'cachet-sans-demande-en-attente' }) })
    } else if (corps === null) {
      await route.fulfill({ status: 204 })
    } else {
      await route.fulfill({ status: 200, json: corps })
    }
  })
})

/** Bouton visible mais inactif : la décision est refusée avant le clic, la raison étant dite à côté (maquette 02). */
Then('le bouton {string} est désactivé', async ({ page }, nom: string) => {
  await expect(page.getByRole('button', { name: new RegExp(nom, 'i') }).first()).toBeDisabled()
})

/** Connexion à la console, avec MFA : les rôles de la plateforme ne sont accordés qu'après elle (référentiel role-portail). */
When('je me connecte à la console avec MFA en tant que {string}', async ({ page, monde }, personne: string) => {
  const courriel = substituer(personne, monde.variables)
  await page.goto(`${CONSOLE}/connexion`)
  await page.getByRole('main').getByRole('button', { name: /^Se connecter$/i }).click()
  await page.locator('input[name="username"]').fill(courriel)
  await page.locator('textarea[name="claims"]').fill(JSON.stringify({
    email: courriel, email_verified: true, amr: ['pwd', 'mfa'], aud: [process.env.VINASIGN_PORTAIL_AUDIENCE ?? 'api://vinasign-bdd'],
  }))
  await page.getByRole('button', { name: /Sign-in/i }).or(page.locator('input[type=submit]')).first().click()
  await expect(page.getByRole('button', { name: /Se déconnecter/i })).toBeVisible()
})

/** Export du journal choisi dans le champ de fichier désigné par son libellé ; son contenu est produit par le harnais. */
When('je joins l\'export du journal {string} dans le champ {string}', async ({ page }, fichier: string, champ: string) => {
  await page.getByLabel(new RegExp(champ, 'i')).setInputFiles({ name: fichier, mimeType: 'application/json', buffer: Buffer.from(EXPORT_JOURNAL) })
})

/** Écran de la console par son chemin ; « {revocation} » et « {demande} » désignent celles de la maquette. */
When('j\'ouvre la console sur {string}', async ({ page }, chemin: string) => {
  const cible = chemin.replace('{revocation}', ID_REVOCATION).replace('{demande}', ID_DEMANDE)
  if (page.url().startsWith(CONSOLE)) {
    // Navigation dans l'application, comme un lien : un rechargement effacerait les jetons, tenus en mémoire seulement
    // (VS-ADR-009), et renverrait à la connexion.
    await page.evaluate((c) => { history.pushState(null, '', c); dispatchEvent(new PopStateEvent('popstate')) }, cible)
    await expect(page).toHaveURL(CONSOLE + cible)
  } else {
    await page.goto(CONSOLE + cible)
  }
  await expect(page.locator('main h1')).toBeVisible()
})
