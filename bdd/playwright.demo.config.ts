import { defineConfig, devices } from '@playwright/test'

// En-tête d'un vrai Chrome en français : une liste pondérée, pas une seule balise (l'API la refusait : 400).
const ACCEPT_LANGUAGE = { 'Accept-Language': 'fr-CA,fr;q=0.9,en-US;q=0.8,en;q=0.7' }

/**
 * Démonstration filmée (demo/) : 1280 × 720, enregistrement continu, contre la plateforme démarrée comme pour la BDD.
 * Vitesse réelle : chaque action d'entrée est espacée (slowMo), la saisie se fait caractère par caractère (demo/camera.ts).
 */
const RALENTI = Number(process.env.DEMO_RALENTI_MS ?? 220)
const PORTAIL = process.env.BDD_PORTAIL_URL ?? `http://localhost:${process.env.VINASIGN_PORTAIL_PORT ?? 4300}`
const SIGNATAIRE = process.env.BDD_SIGNATAIRE_URL ?? `http://localhost:${process.env.VINASIGN_SIGNATAIRE_PORT ?? 4301}`
const CONSOLE = process.env.BDD_CONSOLE_URL ?? `http://localhost:${process.env.VINASIGN_CONSOLE_PORT ?? 4302}`

export default defineConfig({
  testDir: 'demo',
  workers: 1,
  timeout: 3_600_000,
  expect: { timeout: 30_000 },
  reporter: [['list']],
  outputDir: 'test-results-demo/brut',
  use: { baseURL: PORTAIL, locale: 'fr-CA', extraHTTPHeaders: ACCEPT_LANGUAGE, viewport: { width: 1280, height: 720 }, video: { mode: 'on', size: { width: 1280, height: 720 } },
    launchOptions: { slowMo: RALENTI } },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'], locale: 'fr-CA', extraHTTPHeaders: ACCEPT_LANGUAGE, viewport: { width: 1280, height: 720 } } }],
  webServer: [
    { command: 'npx ng serve portail', cwd: '../web', url: PORTAIL, reuseExistingServer: true, timeout: 180_000 },
    { command: 'npx ng serve signataire', cwd: '../web', url: SIGNATAIRE, reuseExistingServer: true, timeout: 180_000 },
    { command: 'npx ng serve confiance', cwd: '../web', url: CONSOLE, reuseExistingServer: true, timeout: 180_000 },
  ],
})
