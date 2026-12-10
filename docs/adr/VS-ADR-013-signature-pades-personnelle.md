# VS-ADR-013 — Moment de la signature PAdES personnelle d'un signataire

- **Statut** : Acceptée (2026-12-10)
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

## Décision

L'option 2 est retenue.

- Aucune conversion n'a lieu après l'envoi. La seule conversion, celle des formats bureautiques en PDF (VS-035), se
  fait déjà au dépôt : aucune signature personnelle n'est apposée sur un document encore appelé à être converti.
- Chaque action « signer » d'un signataire dont le niveau exige un certificat personnel produit une **version
  incrémentale** :
  - le niveau est un attribut du référentiel `niveau-authentification`, par exemple `certificatPersonnel` ;
  - le signataire doit avoir une vérification d'identité retenue et fraîche.
- La finalisation reprend la dernière version incrémentale, puis ajoute le cachet en signature d'**approbation**,
  l'horodatage et le DSS. Une signature de certification (DocMDP) n'est pas possible ici : l'ISO 32000 l'exige en
  **première** signature du document, et la signature personnelle la précède.
- Seules les enveloppes dont un signataire exige un certificat personnel se signent par révisions ; chacun de leurs
  signataires appose alors ses champs à son tour. Les autres enveloppes se composent toujours à la finalisation.
- Un échec d'émission refuse l'action « signer » avec un motif clair. Le signataire peut réessayer après une nouvelle
  vérification. Rien n'est consigné comme signé.

## Conséquences

- La finalisation change de rôle. Les tests `FinaliserEnveloppesTest`, la caractérisation et l'oracle DSS
  (`conformite/oracle-dss`) doivent être revus pour des documents qui portent plusieurs signatures.
- Les signatures en parallèle (même ordre) se sérialisent : deux signataires d'un même ordre signent la dernière
  version, l'un après l'autre. Un verrou par enveloppe est nécessaire.
- Le stockage conserve chaque version incrémentale (WORM), comme les versions actuelles.
- Les niveaux d'assurance définitifs de la PC (VS-200) restent à confronter à l'attribut `certificatPersonnel`.

## Mise en œuvre (VS-130)

- Référentiel `niveau-authentification` : `avance` porte `certificatPersonnel` et `prealable = identite-verifiee`. La
  session doit atteindre le niveau préalable avant de signer ; le certificat complète le niveau au moment de signer.
- `ReviserDocument` : verrou de l'enveloppe (`SELECT … FOR UPDATE`), apposition incrémentale des champs du signataire
  (`CompositionDocument.reviser`), puis `SignaturePersonnelle`. La révision est conservée sous la nature `revision`.
  La dernière révision est la plus longue, puisqu'une révision incrémentale ne fait qu'ajouter des octets.
- `SignaturePersonnellePades` : vérification d'identité réussie de la session, de 15 minutes au plus
  (`vinasign.session.verification-identite.fraicheur`), certificat éphémère par `CertificatsIndividuels`, signature
  CAdES (PAdES-B-T si une autorité d'horodatage est configurée).
- Refus : `verification-identite-perimee` (403) ou `signature-personnelle-indisponible` (409). La transaction de l'acte
  est annulée : rien n'est consigné comme signé.
