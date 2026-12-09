# Oracle de validation EU DSS (VS-192)

La vérification publique de VinaSign rend, pour chaque signature, l'indication d'ETSI EN 319 102-1 (`total-passed`,
`total-failed`, `indeterminate`) et sa sous-indication. Ce projet confronte ces résultats à ceux d'EU DSS, implémentation
de référence de la Commission européenne, sur un corpus produit par le serveur.

```sh
./comparer.sh
```

1. `PadesLtaTest.le_corpus_de_validation_est_ecrit_pour_l_oracle` écrit le corpus dans `serveur/target/corpus-validation` :
   les PDF, l'ancre de l'AC d'essai, et `vinasign.json` (indications de VinaSign).
2. `OracleDss` valide chaque PDF avec la politique par défaut de DSS, en ne faisant confiance qu'à l'ancre et **sans
   réseau**, comme VinaSign. Il écrit `dss.json`.
3. `comparer.mjs` échoue sur tout écart qui n'est pas motivé dans [ecarts.json](ecarts.json).

| Cas | Ce qu'il éprouve | VinaSign et DSS |
|---|---|---|
| `lta-sain` | PAdES-B-LTA, CRL et OCSP « bon » dans le DSS | `total-passed` |
| `lta-revoque-avant-preuve` | Cachet révoqué avant le jeton de la signature | `indeterminate` / `revoked-no-poe` |
| `lta-revoque-apres-preuve` | Cachet révoqué après le jeton : la preuve d'existence protège | `total-passed` |
| `b-b-avec-crl` | PAdES-B-B, CRL de l'émetteur dans le DSS | `total-passed` |
| `b-b-altere` | Un octet couvert par la signature modifié | `total-failed` / `hash-failure` |

## Pourquoi un projet séparé

DSS embarque PDFBox 3 et le serveur PDFBox 2, dans les mêmes paquets : ils ne peuvent partager un classpath. L'oracle
n'est pas livré et reste hors des portes de couverture ; il tourne dans la chaîne complète (`ci.sh`).

## Écart résolu

La première comparaison rendait `total-failed` / `revoked` côté VinaSign pour un cachet révoqué avant sa preuve
d'existence, contre `indeterminate` / `revoked-no-poe` pour DSS. EN 319 102-1 § 5.5.4 donne raison à DSS : le processus
s'arrête sur INDETERMINATE / REVOKED_NO_POE quand la meilleure heure de signature suit la révocation. VinaSign a été
corrigé ; aucun écart n'est admis aujourd'hui.

## Limites connues

- Fraîcheur des CRL et réponses OCSP non contrôlée par rapport à l'heure de la preuve (`thisUpdate`/`nextUpdate`).
- Contraintes cryptographiques de la politique (longueurs, algorithmes dépréciés) non évaluées par VinaSign.
- Les horodatages de document ne reçoivent pas leur propre validation de chaîne de preuve d'archivage (§ 5.6.3).

Chacune s'ajoutera au corpus avec son cas, à mesure qu'elle sera traitée.
