# Terminologie de VinaSign — termes admis et termes réservés

| | |
|---|---|
| Version | 0.1 (projet, avant avis juridique) |
| Story | VS-205 |
| Contrôle automatisé | `serveur` : `TerminologieTest` (contrat OpenAPI, traductions du portail et du signataire, référentiels) ; `confiance` : `PolitiquesRedigeesTest` (CP, DPC, PH, DPH) |

## 1. Pourquoi

Certains mots ont un sens réglementaire. Une « signature qualifiée » ou un « prestataire qualifié » désigne, en droit
européen (eIDAS), un service audité et inscrit sur une liste de confiance nationale. Une « autorité reconnue » laisse
entendre une inscription dans les magasins de confiance des éditeurs (Adobe AATL, navigateurs) ou une désignation par
un gouvernement. VinaSign n'a ni l'un ni l'autre avant l'audit (VS-203) et la décision d'Adobe (VS-204) : employer
ces mots serait une représentation trompeuse envers les clients et les signataires.

Ce document fixe le vocabulaire jusqu'à l'avis juridique ([mandat](mandat-avis-juridique.md)). L'avis peut lever une
réserve, ou en ajouter. Toute modification passe par une nouvelle version de ce document **et** du motif de
`TerminologieTest`, dans le même changement.

## 2. Termes réservés

Ces termes sont interdits sur toute surface publique : interface, courriels, contrat d'API, SDK, politiques publiées,
documentation commerciale. La règle vaut en français et en anglais, y compris dans un nom de champ d'API.

| Terme réservé | Pourquoi | Formulation admise |
|---|---|---|
| qualifié, qualifiée (signature, cachet, horodatage, prestataire) / *qualified* | Niveau eIDAS ; suppose un audit et une liste nationale | « signature électronique avancée », « cachet électronique de l'organisation », « horodatage RFC 3161 » |
| reconnu, reconnue (autorité, ancre, certificat) / *recognised*, *recognized* | Laisse croire à une inscription chez un éditeur ou un État | « sur la liste de confiance VinaSign », « ancre de confiance VinaSign » |
| certifié (service, plateforme) / *certified* | Suppose un organisme certificateur. Le sens technique reste admis dans les politiques : une AC « certifie » une clé, un HSM est « certifié FIPS 140-3 » | « audit de préparation réalisé », puis, après l'audit, la mention exacte du rapport |
| conforme à eIDAS / *eIDAS compliant* | Le cadre européen ne s'applique pas à un prestataire québécois non inscrit | « profils de certificat inspirés des normes ETSI EN 319 411 et 319 412 » |
| valeur légale garantie / *legally binding guaranteed* | Seul un tribunal apprécie la valeur probante | « éléments de preuve conservés : intégrité, horodatage, journal d'audit chaîné » |

## 3. Termes admis

| Terme | Sens dans VinaSign |
|---|---|
| Signature électronique | Toute signature apposée par la plateforme (LCCJTI, art. 39 ; C.c.Q., art. 2827) |
| Signature électronique avancée | Signature liée au signataire, sous son contrôle, et détectant toute modification ultérieure ; certificat individuel éphémère (VS-ADR-012) |
| Cachet électronique de l'organisation | Signature d'une personne morale, clé dans le HSM de Vina (VS-171) |
| Horodatage RFC 3161 | Jeton émis par VinaSign Time (VS-160 à VS-165) |
| Liste de confiance VinaSign | Ancres que la vérification accepte (VS-190), publiées avec leurs empreintes (VS-175) |
| AC émettrice Vina, ICP Vina | Hiérarchie de certification de Vina IT Solution (VS-154, VS-170) |
| Document intègre | Document dont les empreintes signées correspondent au contenu |

## 4. Champ et limites du contrôle automatisé

- **Contrôlé** : le contrat OpenAPI (donc les SDK générés), les traductions des deux interfaces, les changesets de
  données (libellés des référentiels), les politiques de l'ICP.
- **Non contrôlé, relu à la main** : les pages commerciales hors dépôt, les présentations, les courriels rédigés par les
  organisations clientes dans leurs propres modèles.
- **Hors champ** : le code interne et ses commentaires, où « reconnu » garde son sens courant (une méthode
  d'authentification « reconnue comme multifacteur »). Ce sens ne fait aucune promesse au client.
