# VS-ADR-014 — Clé de données apportée par l'organisation (BYOK)

- **Statut** : Proposé
- **Date** : 2026-12-09
- **Précise** : [VS-ADR-006](VS-ADR-006-isolation-multi-organisation.md) (isolation multi-organisation)
- **Story** : VS-133 (« apporter ma propre clé »)

## Contexte et problème

- Un client entreprise veut que ses documents soient chiffrés sous une clé **qu'il détient** dans son propre coffre
  (Azure Key Vault, AWS KMS, HSM géré). Révoquer cette clé doit rendre ses données illisibles pour VinaSign, sans
  attendre une suppression.
- Les documents vivent dans le stockage objet. Ce stockage est verrouillé en écriture unique (WORM) pour les documents
  signés et les preuves (VS-110, VS-112).
- Le journal de preuve doit rester vérifiable : il ne contient que des empreintes, jamais le contenu.
- Le choix d'un fournisseur de clés est une configuration, jamais une condition dans le métier.

## Facteurs de décision

- Révoquer la clé rend illisible **tout** ce qui a été chiffré sous elle, sans réécrire des objets WORM.
- VinaSign ne voit jamais la clé de l'organisation en clair.
- Le coût par document reste raisonnable : un appel au coffre du client par document est trop lent.
- La plateforme reste utilisable sans BYOK, avec ses propres clés.

## Options envisagées

1. **Chiffrement côté stockage avec la clé du client** (SSE-KMS, clé gérée par le client). La solution est native,
   mais elle lie le client à notre fournisseur de stockage et à son KMS, et ne couvre pas la base. Elle est écartée
   comme mécanisme unique.
2. **Chiffrement d'enveloppe par l'application.**
   - Une clé de données (DEK) AES-256-GCM par organisation et par période. Elle est enveloppée (*wrap*) par la clé de
     l'organisation (KEK) dans son coffre, et seule sa forme enveloppée est conservée en base.
   - Les objets sont chiffrés avant l'écriture. La DEK déballée n'existe qu'en mémoire, avec une durée courte.
   - Révoquer la KEK empêche de déballer la DEK : les objets deviennent illisibles, alors qu'ils restent en place.
3. **Une clé du client par objet.** La révocation est la plus fine, mais coûte un appel au coffre par document. Cette
   option est écartée.

## Décision proposée

L'option 2 est proposée.

- **Ports** :
  - `CleDeDonnees` (domaine du stockage) : chiffrer et déchiffrer un objet.
  - `CoffreDeCles` : envelopper et déballer une DEK.
- **Adaptateurs** :
  - `coffre-plateforme` : défaut ; la KEK est celle de la plateforme.
  - `azure-key-vault` : wrapKey/unwrapKey par l'API REST, avec une identité gérée.
  - Plus tard, `aws-kms`.
- Le coffre d'une organisation, et l'URI de sa clé, sont des réglages de l'organisation, validés par un appel d'essai
  (wrap puis unwrap) avant d'être retenus.
- Les objets sont chiffrés par un **décorateur de `StockageDocuments`**. L'en-tête de chaque objet porte la version de
  la DEK et un nonce. L'empreinte du journal reste celle du **clair**, si bien que la preuve ne dépend pas de la clé.
- **Révocation** : un déballage refusé lève `CleOrganisationRevoquee`. L'API répond 423 (*Locked*), avec un motif qui
  le dit, et l'événement est consigné.
- **Rotation** : une nouvelle DEK enveloppée par la nouvelle KEK s'applique aux objets nouveaux. Les anciennes DEK sont
  ré-enveloppées sans toucher aux objets.

## Conséquences

- Le service de vérification publique ne lit pas les documents stockés : il n'est pas touché. Le dossier de preuve
  exporté est déchiffré à la volée.
- La finalisation et l'archivage déballent la DEK de l'organisation. Si la clé est révoquée, ils échouent et
  l'alertent, plutôt que de produire un document non chiffré.
- Les essais contractuels de `StockageDocuments` doivent passer sur la version chiffrée. Le coffre Azure s'éprouve
  contre un émulateur (Lowkey Vault) avec Testcontainers.
- La décision reste à valider par un pair avant le code, et à confronter à la PC et à l'EFVP (révocation, conservation
  des preuves).
