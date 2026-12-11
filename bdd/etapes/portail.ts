import { expect, type Page } from '@playwright/test'
import { Then, When } from './fixtures'
import { readFileSync } from 'fs'
import { join } from 'path'
import { PDF_MINIMAL, substituer } from '../outils/cas'
import { utilisateurPlateforme } from '../outils/application'

/**
 * Connexion au portail par son fournisseur d'identité (VS-ADR-009) : code d'autorisation avec PKCE, chez le fournisseur
 * OIDC du bac à sable en connexion interactive. La personne saisit son identité et ses revendications (courriel
 * attesté, méthode d'authentification, audience de l'API), comme le ferait l'annuaire de son organisation.
 */
async function connecter(page: Page, courriel: string, amr: string[]): Promise<void> {
  await page.goto('/')
  await page.getByRole('button', { name: /^Se connecter$/i }).first().click()
  await page.locator('input[name="username"]').fill(courriel)
  await page.locator('textarea[name="claims"]').fill(JSON.stringify({
    email: courriel, email_verified: true, amr, aud: [process.env.VINASIGN_PORTAIL_AUDIENCE ?? 'api://vinasign-bdd'],
  }))
  await page.getByRole('button', { name: /Sign-in/i }).or(page.locator('input[type=submit]')).first().click()
  await expect(page.getByRole('button', { name: /Se déconnecter/i })).toBeVisible()
}

When('je me connecte au portail en tant que {string}', async ({ page, monde }, personne: string) => {
  await connecter(page, substituer(personne, monde.variables), ['pwd'])
})

/** Administrateur d'organisation : son rôle n'est accordé qu'après une authentification multifacteur (VS-014). */
When('je me connecte au portail avec MFA en tant que {string}', async ({ page, monde }, personne: string) => {
  await connecter(page, substituer(personne, monde.variables), ['pwd', 'mfa'])
})

/** Document joint au formulaire : un PDF valide d'une page, produit par le harnais (aucun fichier figé). */
When('je joins un document PDF dans le champ {string}', async ({ page }, champ: string) => {
  await page.getByLabel(new RegExp(champ, 'i')).setInputFiles({ name: 'contrat.pdf', mimeType: 'application/pdf', buffer: PDF_MINIMAL })
})

/** Document Word d'essai (bdd/donnees/fichiers/contrat.docx) : la plateforme le convertit en PDF/A au dépôt (VS-035). */
When('je joins le document Word {string} dans le champ {string}', async ({ page }, fichier: string, champ: string) => {
  await page.getByLabel(new RegExp(champ, 'i')).setInputFiles({ name: fichier, mimeType: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
    buffer: readFileSync(join(process.cwd(), 'donnees/fichiers', fichier)) })
})

/** Personne de la plateforme créée par l'exploitation avec ce rôle (référentiel role-portail) ; son courriel devient une variable. */
When('{string} est un utilisateur de la plateforme avec le rôle {string}', async ({ monde }, nom: string, role: string) => {
  monde.variables[nom] = await utilisateurPlateforme(role)
})

/**
 * VinaSign Verify (VS-191) : le bouton renvoie le document vérifié et le navigateur reçoit le rapport en téléchargement.
 * Le texte du rapport est contrôlé côté serveur (PDFBox) ; ici, on vérifie que c'est un PDF balisé dans la langue de la page.
 */
When('je télécharge le rapport par le bouton {string}', async ({ page, monde }, nom: string) => {
  const [telechargement] = await Promise.all([page.waitForEvent('download'), page.getByRole('button', { name: new RegExp(nom, 'i') }).click()])
  monde.variables.rapport = readFileSync((await telechargement.path())!)
  monde.variables.nomRapport = telechargement.suggestedFilename()
})

Then('le rapport téléchargé est un PDF balisé en {string}, nommé {string}', async ({ monde }, langue: string, nom: string) => {
  const rapport = (monde.variables.rapport as Buffer).toString('latin1')
  expect(rapport.startsWith('%PDF-')).toBeTruthy()
  expect(rapport).toContain(`/Lang (${langue})`)
  expect(rapport).toMatch(/\/Marked true/)
  expect(rapport).toContain('/StructTreeRoot')
  expect(monde.variables.nomRapport).toBe(nom)
})
