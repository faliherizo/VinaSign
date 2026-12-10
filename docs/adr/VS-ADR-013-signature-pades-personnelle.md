# VS-ADR-013 — Moment de la signature PAdES personnelle d'un signataire

- **Statut** : Proposé
- **Date** : 2026-12-09
- **Précise** : [VS-ADR-012](VS-ADR-012-certificat-individuel-ephemere.md) (certificat individuel éphémère)
- **Story** : VS-130 (signature avancée avec un certificat personnel)

## Contexte et problème

- VS-173 a livré l'émission du certificat individuel et `SignerAvecCertificatIndividuel` : clé EC P-256 créée dans le
  module, certificat obtenu en mTLS, signature, puis destruction de la clé.
- L'émission exige une vérification d'identité **fraîche** : 15 minutes au plus (`fraicheur`). Le signataire doit donc
  être présent quand le certificat est émis.
- Aujourd'hui, le PDF final n'existe qu'à la **finalisation**. Celle-ci compose les appositions de tous les signataires,
  convertit en PDF/A, puis scelle avec le cachet. Elle a lieu après le dernier signataire, parfois des jours plus tard.
- Une signature PAdES porte sur les octets exacts du document. Elle doit donc être apposée sur une version qui ne
  changera plus que par des révisions incrémentales.

La question est de savoir **quand** et **sur quel document** apposer la signature personnelle de chaque signataire.

## Facteurs de décision

- La vérification d'identité doit être fraîche au moment de l'émission. La clé ne survit pas à la signature.
- Le document final doit rester valide **PAdES B-LTA** : cachet, horodatage et DSS par-dessus les signatures
  personnelles, sans les invalider.
- Les signataires successifs ne doivent pas invalider les signatures déjà apposées.
- Le parcours en mode empreinte et le parcours sans certificat personnel ne doivent pas changer.

## Options envisagées

1. **Signer à la finalisation.** C'est simple, mais le signataire est absent : la vérification n'est plus fraîche et
   le certificat ne peut plus être émis. Cette option est écartée.
2. **Signer au moment où le signataire agit, sur une version de travail.** La composition passe de la finalisation à
   chaque signature :
   - chaque signataire ajoute son apposition visuelle ;
   - sa signature PAdES personnelle est ensuite apposée sur cette version, en révision incrémentale ;
   - la version qui en résulte devient la base du signataire suivant ;
   - la finalisation ne fait plus qu'ajouter le cachet, l'horodatage et le DSS.
3. **Signer une empreinte détachée (CAdES) au moment où le signataire agit**, et l'incorporer au PDF à la
   finalisation. Une signature CAdES détachée ne vaut pas une signature PAdES du document, et la reporter dans le PDF
   en change les octets. Cette option est écartée.

## Décision proposée

L'option 2 est proposée.

- La conversion PDF/A a lieu **à l'envoi**, pas à la finalisation : aucune signature personnelle ne doit être apposée
  sur un document encore appelé à être converti.
- Chaque action « signer » d'un signataire dont le niveau exige un certificat personnel produit une **version
  incrémentale** :
  - le niveau est un attribut du référentiel `niveau-authentification`, par exemple `certificatPersonnel` ;
  - le signataire doit avoir une vérification d'identité retenue et fraîche.
- La finalisation reprend la dernière version incrémentale, puis ajoute le cachet en signature de certification
  (DocMDP 2, ou 3 si l'on admet les annotations), l'horodatage et le DSS.
- Un échec d'émission refuse l'action « signer » avec un motif clair. Le signataire peut réessayer après une nouvelle
  vérification. Rien n'est consigné comme signé.

## Conséquences

- La finalisation change de rôle. Les tests `FinaliserEnveloppesTest`, la caractérisation et l'oracle DSS
  (`conformite/oracle-dss`) doivent être revus pour des documents qui portent plusieurs signatures.
- Les signatures en parallèle (même ordre) se sérialisent : deux signataires d'un même ordre signent la dernière
  version, l'un après l'autre. Un verrou par enveloppe est nécessaire.
- Le stockage conserve chaque version incrémentale (WORM), comme les versions actuelles.
- La décision reste à valider par un pair avant le code. Elle dépend des niveaux d'assurance définitifs de la PC
  (VS-200).
