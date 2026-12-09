# VS-ADR-011 — Fournisseur de confiance choisi par organisation et juridiction

- **Statut** : Proposé
- **Date** : 2026-12-06
- **Précise** : [VS-ADR-010](VS-ADR-010-services-de-confiance-operes-par-vina.md), § « Choix du fournisseur de confiance
  par la configuration »
- **Story** : VS-157

## Contexte et problème

- VS-ADR-010 fait de VinaSign Trust le fournisseur de confiance par défaut et laisse un tiers comme adaptateur optionnel.
  Il ne dit pas comment une organisation choisit, ni où vit ce choix.
- Une organisation peut exiger un tiers. Par exemple, elle veut une reconnaissance immédiate par Adobe avant que la racine
  Vina y soit admise (risque de la feuille de route, § 7).
- Le choix dépend de la juridiction (Québec, fédéral, et d'autres plus tard). Aujourd'hui, une enveloppe ne porte pas
  encore sa juridiction.
- La règle « tout est dynamique » s'applique : aucune liste de fournisseurs dans le code. Une valeur ajoutée en base doit
  être visible sans redéploiement. Le choix d'un adaptateur est une configuration, jamais une condition dans le métier.

## Facteurs de décision

- OCP : un nouveau fournisseur s'ajoute par une valeur de référentiel et une entrée de configuration, sans toucher au
  code métier.
- Isolation des contextes : la signature ne lit ni le référentiel ni le choix de l'organisation.
- Un choix devenu inapplicable ne doit pas bloquer une signature.
- La sécurité doit être assurée : un fournisseur n'est choisissable que si la plateforme sait le servir.

## Options envisagées

1. **Fournisseur dans la configuration de la plateforme, un seul pour tous.** Cette option est simple, mais elle ne
   répond pas à une organisation qui exige un tiers.
2. **Colonne `fournisseur` sur l'organisation, valeurs en `enum`.** Elle viole la règle « tout est dynamique », et un
   ajout exige un redéploiement.
3. **Référentiel des fournisseurs, choix par organisation et juridiction, registre d'adaptateurs configuré (retenue).**

## Décision

- **Référentiels**
  - `juridiction` porte d'abord `ca-qc` et `ca`.
  - `fournisseur-confiance` porte d'abord `vinasign-trust`. Ses attributs sont :
    - `adaptateur` : code d'adaptateur de la configuration ;
    - `par-defaut` : `"true"` ;
    - `juridictions` : codes séparés par des espaces ; absent, il couvre toutes les juridictions.
  - Une valeur peut être propre à une organisation, par la RLS du référentiel existante.
- **Choix**
  - Table `fournisseur_confiance_organisation (tenant_id, juridiction, fournisseur)`, sous RLS.
  - L'API est `GET /api/v1/trust-providers` et `PUT /api/v1/trust-providers/{juridiction}`, réservée à l'administrateur de
    l'organisation.
  - Le choix est consigné au journal d'audit (`fournisseur-confiance-choisi`).
- **Domaine** (`CatalogueFournisseurs`)
  - Fournisseur effectif : le choix tant qu'il reste actif et couvre la juridiction, sinon le premier fournisseur par
    défaut qui la couvre.
  - Un fournisseur est choisissable s'il est actif, couvre la juridiction et a un adaptateur configuré. Sinon, le choix
    est refusé en 422 avec un type de problème dédié.
- **Registre d'adaptateurs** (`CachetsParFournisseur`, contexte `signature`)
  - Il associe un `Cachet` à chaque code d'adaptateur.
    - `vinasign.confiance.fournisseurs.plateforme` désigne le cachet de la plateforme.
    - `vinasign.confiance.fournisseurs.horodatage.<adaptateur>` donne les autorités d'horodatage d'un adaptateur tiers.
  - La signature demande le cachet de l'organisation par le port `CachetsDesOrganisations`.
  - Elle lit l'adaptateur par le port commun `FournisseursDeConfiance`.
- **Juridiction de résolution** : `vinasign.confiance.juridiction` (défaut `ca-qc`), tant que les enveloppes ne portent
  pas la leur.

## Conséquences

- La signature d'empreinte (`SignerEmpreinte`) passe par le fournisseur de l'organisation.
- Le scellement des PDF finalisés et l'archivage à long terme (`ScellementParCachet`) restent sur le cachet de la
  plateforme. Ils s'exécutent hors requête, sans organisation courante. Les y amener demande de passer l'organisation de
  l'enveloppe au port `ScellementDocuments` ; c'est une suite de VS-157.
- Un adaptateur tiers partage aujourd'hui la clé de cachet de la plateforme et ne change que l'horodatage. Un tiers qui
  émet aussi le certificat demandera son propre `CleDeSignature`, ajouté au registre sans toucher au métier.
- Le retrait d'un adaptateur de la configuration, alors qu'une organisation l'a choisi, fait échouer franchement la
  signature (`IllegalStateException`) au lieu de retomber en silence sur un autre fournisseur. C'est voulu : le
  fournisseur signataire fait partie de la preuve.
- L'écran du portail pour ce choix reste à faire. Il chargera les listes depuis `/api/v1/referentiels` et
  `/api/v1/trust-providers`.
