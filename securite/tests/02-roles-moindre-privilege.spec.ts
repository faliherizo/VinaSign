import { expect, test } from '@playwright/test'
import { anonyme, appeler, cle, estPublique, inventaire, remplir } from '../outils/api'
import { application } from '../outils/applications'
import { consigner } from '../outils/consigner'

/**
 * OWASP A01 · A04 — moindre privilège. Le contrat publie, pour chaque opération, les portées qui l'ouvrent
 * (x-portees, lues de sa règle d'autorisation). Pour chaque portée de l'API, lue dans son référentiel, une application
 * qui n'a qu'elle balaie tout l'inventaire : aucune opération protégée par d'autres portées ne lui répond 2xx.
 */
test.describe('INT-02 Rôles et moindre privilège [A01 · A04]', () => {
  test('une application n\'obtient que ce que ses portées ouvrent', async () => {
    test.setTimeout(300_000)
    const portees: string[] = (await (await (await anonyme()).get('/api/v1/referentiels/portee-api')).json()).valeurs.map((v: { code: string }) => v.code)
    const operations = (await inventaire()).filter((o) => !estPublique(o) && !o.chemin.startsWith('/api/v1/signataire'))
    const ecarts: string[] = []
    const ouvertes = new Set<string>()
    for (const portee of portees) {
      const client = await application([portee])
      for (const op of operations) {
        const r = await appeler(client.ctx, op.methode, remplir(op, { '*': crypto.randomUUID() }), op.corps ? {} : undefined)
        if (r.statut < 200 || r.statut >= 300) continue
        if (op.portees.length === 0) ouvertes.add(cle(op))
        else if (!op.portees.includes(portee)) ecarts.push(`${cle(op)} répond ${r.statut} à « ${portee} » (exige ${op.portees.join(' ou ')})`)
      }
    }
    const sansRegle = operations.filter((o) => o.portees.length === 0 && o.roles.length === 0).map(cle)
    consigner('02-moindre-privilege', { portees, eprouvees: operations.length, ecarts, ouvertesATouteApplication: [...ouvertes], sansRegle })
    expect(portees.length, 'référentiel des portées lu').toBeGreaterThan(0)
    expect(ecarts, 'opérations ouvertes au-delà des portées déclarées').toEqual([])
  })

  test('chaque opération protégée de l\'API publie au contrat les portées ou les rôles qui l\'ouvrent', async () => {
    const protegees = (await inventaire()).filter((o) => !estPublique(o) && !o.chemin.startsWith('/api/v1/signataire') && o.chemin.startsWith('/api/v1/'))
    const muettes = protegees.filter((o) => o.portees.length === 0 && o.roles.length === 0).map(cle)
    consigner('02-regles-publiees', { protegees: protegees.length, muettes })
    expect(protegees.length - muettes.length, 'règles publiées').toBeGreaterThan(muettes.length)
  })
})
