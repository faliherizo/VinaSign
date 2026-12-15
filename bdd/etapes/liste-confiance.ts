import { execFileSync } from 'child_process'
import { X509Certificate } from 'crypto'
import { mkdtempSync, readFileSync, rmSync } from 'fs'
import { tmpdir } from 'os'
import { join } from 'path'
import { expect, type Locator, type Page } from '@playwright/test'
import { Given, Then, When } from './fixtures'
import { administrateurPlateforme, jetonPortail } from '../outils/application'
import { substituer } from '../outils/cas'

/** Liste de confiance tenue à l'écran par l'administrateur de la plateforme (VS-190). */

const LISTE = '/api/v1/platform/trust-list'

const groupee = (x: X509Certificate) => x.fingerprint256

function ancre(page: Page, x: X509Certificate): Locator {
  return page.locator('ul.elements > li').filter({ hasText: groupee(x) })
}

/** Autorité neuve à chaque scénario, produite par OpenSSL ; sa clé est effacée aussitôt. */
Given('{string} est le certificat d\'une nouvelle autorité de certification', async ({ monde }, nom: string) => {
  const dossier = mkdtempSync(join(tmpdir(), 'vs-ac-'))
  try {
    execFileSync('openssl', ['req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-days', '30', '-subj', `/CN=AC ${monde.variables.unique}`,
      '-addext', 'keyUsage=critical,keyCertSign,cRLSign', '-keyout', join(dossier, 'ac.key'), '-out', join(dossier, 'ac.pem')], { stdio: 'ignore' })
    monde.variables[nom] = new X509Certificate(readFileSync(join(dossier, 'ac.pem')))
  } finally {
    rmSync(dossier, { recursive: true })
  }
})

/** Certificat publié par l'autorité du bac à sable, celle qui émet le cachet et l'horodatage de la plateforme d'essai. */
Given('{string} est le certificat de l\'autorité du bac à sable, absente de la liste de confiance', async ({ monde, request }, nom: string) => {
  const icp = process.env.BDD_ICP_URL ?? `http://localhost:${process.env.VS_ICP_PORT ?? 28090}`
  const x = new X509Certificate(await (await request.get(`${icp}/ac.cer`)).body())
  monde.variables[nom] = x
  const empreinte = groupee(x).replaceAll(':', '').toLowerCase()
  const headers = { Authorization: `Bearer ${await jetonPortail(await administrateurPlateforme(), true)}` }
  const liste = await (await request.get(LISTE, { headers })).json()
  if (liste.ancres.some((a: { empreinte: string }) => a.empreinte === empreinte)) {
    // Reste d'un scénario interrompu : le motif vient du référentiel, comme à l'écran.
    const motifs = (await (await request.get('/api/v1/referentiels/motif-liste-confiance')).json()).valeurs
    const motif = motifs.find((m: { attributs: { operation?: string } }) => m.attributs.operation === 'retrait').code
    expect((await request.post(`${LISTE}/anchors/${empreinte}/removal`, { headers, data: { motif } })).status()).toBe(200)
  }
})

When('je joins le certificat {string} dans le champ {string}', async ({ page, monde }, nom: string, champ: string) => {
  // En DER (.cer), comme le publient les autorités.
  await page.getByLabel(new RegExp(champ, 'i')).setInputFiles({ name: 'autorite.cer', mimeType: 'application/pkix-cert', buffer: (monde.variables[nom] as X509Certificate).raw })
})

Then('je vois l\'empreinte de {string} à comparer', async ({ page, monde }, nom: string) => {
  await expect(page.locator('form .empreinte')).toHaveText(groupee(monde.variables[nom] as X509Certificate))
})

Then('{string} est parmi les ancres en vigueur', async ({ page, monde }, nom: string) => {
  await expect(ancre(page, monde.variables[nom] as X509Certificate)).toBeVisible()
})

Then('{string} n\'est plus parmi les ancres en vigueur', async ({ page, monde }, nom: string) => {
  await expect(ancre(page, monde.variables[nom] as X509Certificate)).toHaveCount(0)
})

When('j\'ouvre le retrait de l\'ancre {string}', async ({ page, monde }, nom: string) => {
  await ancre(page, monde.variables[nom] as X509Certificate).getByRole('button', { name: 'Retirer cette ancre' }).click()
})

/** Document conservé par une étape « conserver » d'un cas, remis à la vérification publique comme le ferait son destinataire. */
When('je joins le document {string} conservé dans le champ {string}', async ({ page, monde }, nom: string, champ: string) => {
  const buffer = (monde as { fichiers?: Record<string, Buffer> }).fichiers?.[nom]
  if (!buffer) throw new Error(`Aucun document conservé sous « ${nom} »`)
  await page.getByLabel(new RegExp(substituer(champ, monde.variables), 'i')).setInputFiles({ name: `${nom}.pdf`, mimeType: 'application/pdf', buffer })
})
