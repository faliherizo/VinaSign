# VS-ADR-017 — Cachet d'une autorité externe, clé dans Azure Key Vault

- **Statut** : Proposé
- **Date** : 2026-12-15
- **Précise** : [VS-ADR-010](VS-ADR-010-services-de-confiance-operes-par-vina.md), qui garde l'autorité partenaire et Key
  Vault comme options, et [VS-ADR-003](VS-ADR-003-plateforme-de-confiance-operee.md)
- **Story** : VS-158

## Contexte et problème

- La démonstration OVH scelle avec une autorité de démonstration. `/verifier` affiche « Signée par … Cachet électronique
  du bac à sable », y compris pour les contrats des applications clientes.
- La hiérarchie propre à Vina (VS-ADR-010) demande des HSM, une cérémonie et des audits. Adobe Reader ne lui fera pas
  confiance avant son inscription au programme AATL, été 2028 au plus tôt (VS-204).
- La direction veut d'ici là un cachet au nom de l'entreprise, auquel les lecteurs PDF courants fassent confiance.

## Facteurs de décision

- Clé non exportable dans un module matériel ; aucune clé privée sur le VPS.
- Aucune dépendance du code à une autorité : elle est un choix commercial, révisable.
- Une erreur de certificat doit se voir avant la mise en service, pas sur un contrat.
- Le cachet **et** l'horodatage doivent remonter à la liste de confiance : `/verifier` n'affiche « valides » qu'à cette
  condition.

## Options envisagées

1. **Certificat AATL d'une autorité commerciale, clé dans Key Vault Premium (retenue).** L'adaptateur `key-vault` existe
   (VS-031).
2. **Certificat AATL sur jeton USB.** Il faudrait brancher le jeton sur un serveur dont Vina ne dispose pas : le VPS est
   loué.
3. **Signature à distance chez l'autorité (API CSC).** Pas de coffre à tenir, mais un adaptateur à écrire et une
   dépendance de disponibilité à chaque contrat. Repli si l'autorité refuse Key Vault.
4. **Attendre la hiérarchie de Vina.** Aucun effet dans Adobe Reader avant 2028.

## Décision

- **Cachet de la plateforme** : `VINASIGN_CACHET_FOURNISSEUR=key-vault`. Sur OVH, `deployer.sh` ajoute alors
  `docker-compose.key-vault.yml`. Sans ce réglage, rien ne change.
- **Autorité pressentie : GlobalSign.** Les scripts et le code n'en dépendent pas. GlobalSign ne publie rien sur Key
  Vault pour ses certificats AATL : son accord écrit est une **condition préalable à l'achat**.
- **Clé** : RSA 3072, `RSA-HSM`, non exportable, créée dans le coffre par la demande de certificat.
- **Identité du serveur** : principal de service, rôle « Key Vault Crypto User » sur cette seule clé, secret d'un an.
  Une identité gérée est impossible hors d'Azure.
- **Démarrage** : le serveur signe une empreinte d'essai et refuse de démarrer si le certificat n'est pas celui de la clé.
- **Horodatage** : celui de l'autorité du certificat remplace celui de la démonstration, dans la même bascule.
- **Mise en service** : `cachet-key-vault.sh` contrôle tout avant de redémarrer, et rétablit l'ancien cachet en cas
  d'échec.

## Conséquences

- **Positives** : le nom vérifié de l'entreprise apparaît sur les documents ; la clé ne se trouve plus sur le VPS.
- **Négatives** :
  - chaque scellement dépend d'Azure et de l'horodatage de l'autorité. S'ils sont injoignables, il échoue ;
  - le secret Azure et le certificat expirent : deux échéances à suivre ;
  - coût annuel du certificat, du coffre et, selon l'offre, du volume de signatures.
- **Documents déjà scellés** : ils gardent leur mention. L'autorité de démonstration reste en service pour publier leur
  révocation. Retirer son ancre les ferait passer hors de la liste de confiance : décision distincte.
- **Cachets d'organisation** (VS-171) : ils relèvent toujours de l'AC Vina. Ici, toutes les organisations partagent le
  cachet de l'entreprise.
- **Promesse commerciale** : inchangée. Ni « qualifiée » ni « reconnue » (VS-205) ; l'avis juridique reste attendu.
- **Vérification** : `CleKeyVaultTest`, `ClesKeyVaultContratTest` (SDK Azure réel contre un émulateur de coffre),
  `infra/cachet-externe/essais/verifier.sh`, lancé par `infra/verifier.sh`. La recette sur le vrai coffre reste à faire.
