// Compare les indications de VinaSign (vinasign.json) à celles de l'oracle EU DSS (dss.json) pour chaque cas du corpus.
// Un écart n'est admis que s'il est motivé dans ecarts.json ; un écart motivé qui ne se produit plus doit être retiré.
// Usage : node comparer.mjs <dossier du corpus>
import { readFileSync } from 'node:fs'
import { join, dirname } from 'node:path'
import { fileURLToPath } from 'node:url'

const corpus = process.argv[2]
const lire = (f) => JSON.parse(readFileSync(f, 'utf8'))
const vinasign = lire(join(corpus, 'vinasign.json'))
const dss = lire(join(corpus, 'dss.json'))
const { ecarts } = lire(join(dirname(fileURLToPath(import.meta.url)), 'ecarts.json'))
const egal = (a, b) => a.indication === b.indication && a.sousIndication === b.sousIndication
let echecs = 0
for (const cas of Object.keys(vinasign)) {
  if (!dss[cas]) {
    console.error(`${cas} : absent du rapport de l'oracle`)
    echecs++
  } else if (egal(vinasign[cas], dss[cas])) {
    if (ecarts[cas]) {
      console.error(`${cas} : concordant, l'écart motivé est à retirer d'ecarts.json`)
      echecs++
    } else {
      console.log(`${cas} : concordant (${dss[cas].indication})`)
    }
  } else if (ecarts[cas]) {
    console.log(`${cas} : écart motivé — ${ecarts[cas]}`)
  } else {
    console.error(`${cas} : VinaSign ${JSON.stringify(vinasign[cas])}, oracle ${JSON.stringify(dss[cas])}`)
    echecs++
  }
}
process.exit(echecs === 0 ? 0 : 1)
