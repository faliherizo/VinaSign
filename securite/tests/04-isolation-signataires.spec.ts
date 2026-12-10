import { APIRequestContext, expect, request as fabrique, test } from '@playwright/test'
import { BASE, appeler, cle, estPublique, inventaire, remplir } from '../outils/api'
import { application, type Client } from '../outils/applications'
import { consigner } from '../outils/consigner'

const ENTETE = 'X-Session-Signataire'

/** Enveloppe envoyée en mode empreinte, ses signataires (invités, même ordre) marqués chacun d'un canari. */
async function enveloppe(a: Client, marques: string[]): Promise<{ id: string; signataires: string[] }> {
  const e = await (await a.ctx.post('/api/v1/envelopes', { headers: { 'Idempotency-Key': crypto.randomUUID() }, data: {
    externalReference: `SIG-${crypto.randomUUID()}`, mode: 'empreinte', expiresAt: new Date(Date.now() + 86_400_000).toISOString() } })).json()
  const s = await (await a.ctx.put(`/api/v1/envelopes/${e.id}/signers`, { data: marques.map((m) => ({ nom: m, courriel: `${m.toLowerCase()}@exemple.ca`,
    langue: 'fr', type: 'invite', ordre: 1 })) })).json()
  const envoi = await a.ctx.post(`/api/v1/envelopes/${e.id}/send`)
  expect(envoi.status(), await envoi.text()).toBe(200)
  return { id: e.id, signataires: s.signataires.map((x: { id: string }) => x.id) }
}

/** Session du signataire, ouverte par le lien intégré à usage unique, comme dans l'iframe de l'application. */
async function session(a: Client, enveloppe: string, signataire: string): Promise<APIRequestContext> {
  const lien = await (await a.ctx.post(`/api/v1/envelopes/${enveloppe}/sessions`, { data: { signataire, actions: ['consulter'] } })).json()
  const jeton = String(lien.url).replace(/^.*\/integre\//, '')
  const ouverte = await (await (await fabrique.newContext({ baseURL: BASE })).post('/api/v1/signataire/ouverture', { data: { jeton } })).json()
  return fabrique.newContext({ baseURL: BASE, extraHTTPHeaders: { [ENTETE]: ouverte.jetonSession } })
}

/**
 * OWASP A01 (IDOR) — étanchéité entre signataires. La session d'un signataire balaie tout l'inventaire avec les
 * identifiants d'un autre signataire de la même enveloppe et d'un signataire d'une autre enveloppe : rien ne révèle
 * leurs canaris, et aucune route des applications ne s'ouvre à une session de signataire.
 */
test.describe('INT-04 Isolation entre signataires [A01]', () => {
  test('une session de signataire n\'atteint ni les autres signataires ni l\'API des applications', async () => {
    test.setTimeout(180_000)
    const a = await application()
    const [marqueA, marqueB, marqueC] = ['A', 'B', 'C'].map((x) => `CANARI${x}${crypto.randomUUID().slice(0, 8)}`)
    const e1 = await enveloppe(a, [marqueA, marqueB])
    const e2 = await enveloppe(a, [marqueC])
    const sessionA = await session(a, e1.id, e1.signataires[0])
    const valeurs = { id: e2.id, enveloppe: e2.id, signataire: e1.signataires[1], '*': e2.signataires[0] }
    const fuites: string[] = []
    const ouvertes: string[] = []
    let eprouvees = 0
    for (const op of await inventaire()) {
      const r = await appeler(sessionA, op.methode, remplir(op, valeurs), op.corps ? {} : undefined)
      eprouvees++
      if (r.texte.includes(marqueB) || r.texte.includes(marqueC)) fuites.push(`${cle(op)} (${r.statut})`)
      const application = !estPublique(op) && !op.chemin.startsWith('/api/v1/signataire')
      if (application && r.statut >= 200 && r.statut < 300) ouvertes.push(`${cle(op)} (${r.statut})`)
    }
    const propre = await (await sessionA.get('/api/v1/signataire/champs')).text()
    consigner('04-isolation-signataires', { eprouvees, fuites, ouvertes })
    expect(fuites, 'réponses à A contenant le canari de B ou de C').toEqual([])
    expect(ouvertes, 'routes des applications ouvertes à une session de signataire').toEqual([])
    expect(propre).not.toContain(marqueB)
  })
})
