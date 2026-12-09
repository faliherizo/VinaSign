# VS-ADR-010 — Services de confiance opérés par Vina : horodatage, autorité de certification, statut, sans tiers

- **Statut** : Proposé
- **Date** : 2026-12-05
- **Modifie** : [VS-ADR-003](VS-ADR-003-plateforme-de-confiance-operee.md) — l'autorité de certification partenaire et
  l'autorité d'horodatage externe deviennent des options, non plus la cible
- **Références** : [feuille de route Confiance](../architecture/09-Feuille-de-route-confiance.md) ;
  [document stratégique](../architecture/VinaSign_Roadmap_Implementation_Trust.md)

## Contexte et problème

- **Objectif de la direction (2026-12-05)** : VinaSign ne dépend d'aucun tiers pour l'horodatage, l'émission et le
  statut des certificats, la protection des clés et la validation des preuves.
- **Aujourd'hui** :
  - en production, VS-ADR-003 prévoit une autorité de certification partenaire (cachets d'organisation, puis
    certificats individuels), une autorité d'horodatage externe avec repli, et Azure Key Vault pour les clés ;
  - en démonstration, une ICP OpenSSL (`infra/bacs-a-sable/icp`, `deploy/ovh/icp`) émet cachet, jetons RFC 3161 et
    réponses OCSP. Elle est commode, mais **inapte à la production** : clés en fichiers, horloge du conteneur non
    surveillée, aucune séparation des rôles ni journal d'audit.
- **La question** : comment Vina opère-t-elle elle-même ces services avec un niveau de sécurité défendable devant un
  auditeur, sans écrire de cryptographie maison, et sans promettre une reconnaissance qu'elle n'a pas encore ?

## Facteurs de décision

- **Indépendance d'exploitation** : aucune dépendance à un service tiers (autorité de certification, autorité
  d'horodatage, coffre de clés infonuagique) sur le chemin de signature.
- **Protection des clés** : clé privée non exportable, dans un module certifié (FIPS 140-3 niveau 3 ou
  EN 419 221-5) ; racine hors ligne ; double contrôle.
- **Pas de cryptographie maison** (ADR-002 du document stratégique) : bibliothèques maintenues et éprouvées seulement
  (Bouncy Castle, PDFBox, OpenSSL pour la vérification croisée).
- **Auditabilité** : WebTrust for CAs, puis éventuellement ETSI EN 319 401, 411 et 421 ; politiques RFC 3647.
- **Nos portes de qualité** : couverture par classe, mutation, tests de contrat par port, Testcontainers. Un produit
  boîte noire y échappe en partie.
- **Ressources** : un VPS partagé en démonstration ; une petite équipe Java.
- **Valeur probante hors de Vina** : un tiers doit pouvoir remonter à une ancre qu'il reconnaît. C'est la limite
  principale de l'indépendance : une racine Vina n'est reconnue par Adobe Reader qu'après audit et inscription.

## Options envisagées

### Moteur d'autorité de certification et d'horodatage

1. **Garder les tiers (VS-ADR-003)**. Reconnaissance immédiate, mais contraire à l'objectif. Coût par jeton et par
   certificat, dépendance contractuelle.
2. **EJBCA Community et SignServer Community, opérés par Vina**. Produits éprouvés, couverture fonctionnelle large.
   En revanche, ce sont deux serveurs Jakarta EE lourds (WildFly, plusieurs Go de mémoire), hors de nos portes de
   qualité. Certaines fonctions sont réservées aux éditions commerciales, et la mise à niveau est pilotée par
   l'éditeur.
3. **Service `confiance` de VinaSign, sur Bouncy Castle et PKCS#11 (retenue, sous réserve du spike VS-150)**.
   RFC 3161, RFC 5280, RFC 6960 et la production de CRL sont des protocoles bornés, que Bouncy Castle implémente déjà.
   Le code propre se limite à l'orchestration, aux politiques, à l'audit et à l'exploitation. Il vit sous nos tests,
   ArchUnit et mutation.
4. **step-ca ou Dogtag**. step-ca n'a pas de TSA et vise d'abord les certificats TLS. Dogtag est lourd et lié à
   l'écosystème Red Hat.

### Protection des clés

1. **Azure Key Vault ou Managed HSM** : un tiers infonuagique, contraire à l'objectif. Il reste un adaptateur possible
   pour un client qui l'exige.
2. **HSM réseau propriété de Vina (retenue)** : deux unités certifiées FIPS 140-3 niveau 3, une par site, sauvegarde
   chiffrée et quorum M de N ; la racine dans un HSM hors ligne distinct. En développement et en CI, SoftHSM2 par la
   même interface PKCS#11.
3. **Fichiers PKCS#12** : réservés aux postes et aux bacs à sable. La production les refuse déjà (VS-031).

### Source de temps de l'autorité d'horodatage

1. **Horloge du système, sans surveillance** : c'est le cas de la démonstration, inacceptable pour une TSA.
2. **chrony avec NTS (RFC 8915) sur au moins trois sources UTC indépendantes, dont UTC(NRC) du Conseil national de
   recherches, écart surveillé, refus d'émettre hors tolérance (retenue)** ; un récepteur GNSS par site, plus tard,
   pour l'autonomie. Une source UTC nationale est une **référence de traçabilité**, pas un fournisseur.

## Décision

- **Un service séparé `confiance`** (module Maven et déployable propres, Java 21, Spring Boot), dans le dépôt
  `vinasign` :
  - un schéma de base propre ;
  - un réseau isolé ; la plateforme l'appelle en mTLS ;
  - seules les routes publiques de la confiance sont exposées : `POST /tsa`, `POST /ocsp`, `GET` des CRL, des
    certificats d'AC et des politiques. Elles sont motivées dans `securite/donnees/surface-publique-confiance.json`,
    distinct de celui de la plateforme, qu'INT-01 confronte à l'inventaire OpenAPI de la plateforme seule.
- **Hiérarchie de l'ICP Vina** :
  - une **racine hors ligne** dans un HSM hors ligne, utilisée seulement en cérémonie : AC subordonnées, CRL racine
    semestrielle ;
  - une **AC émettrice « Signatures »** : cachets d'organisation, certificats individuels ;
  - une **AC émettrice « Infrastructure »** : TSA, délégué OCSP.

  Les profils suivent RFC 5280 et ETSI EN 319 412. Ils sont vérifiés par un linter, sans erreur admise.
- **VinaSign Time** : une TSA RFC 3161 et ETSI EN 319 422, dont la clé est dans le HSM et la politique a un OID Vina.
  Elle est déployée sur deux sites, chacun repli de l'autre. Elle refuse d'émettre quand l'écart d'horloge dépasse la
  tolérance déclarée.
- **Statut** : répondeur OCSP RFC 6960 avec certificat délégué, et CRL périodiques publiées aux points de
  distribution.
- **Clés** : le port `CleDeSignature` gagne un adaptateur PKCS#11. Les tests de contrat s'exécutent contre PKCS#12,
  PKCS#11 (SoftHSM2) et Key Vault.
- **Choix du fournisseur de confiance par la configuration** : un référentiel `fournisseur-confiance` par
  organisation et juridiction, VinaSign Trust par défaut. Un tiers reste un adaptateur configurable, jamais une
  condition dans le métier (règle « tout est dynamique »).
- **Vérification** : le vérificateur ne fait confiance qu'à la **liste de confiance VinaSign**, versionnée, jamais au
  magasin de la JVM. VinaSign Verify est public.
- **Le spike VS-150** confirme le choix du moteur. Il échange l'option 3 contre l'option 2 si l'un de ces critères
  échoue :
  - jetons et certificats conformes, vérifiés par `openssl`, pyHanko et un linter ;
  - p95 de la TSA sous 300 ms ;
  - estimation à moins de 1,5 fois celle d'EJBCA et SignServer.

  **Résultat du spike (2026-12-05) : option 3 confirmée.** Les trois critères sont satisfaits
  ([rapport](../../spikes/vs-150-moteur-icp/README.md)) :
  - 26 contrôles sur 26 réussis (`openssl`, pkilint, pyHanko avec la seule racine Vina) ;
  - p95 de 3 ms à 50 requêtes/s sur SoftHSM2 ;
  - estimation d'environ 1,0 fois celle d'EJBCA.

  Deux conséquences pour T0 :
  - demander un numéro d'entreprise IANA pour les OID de politique ;
  - publier sous un nom pleinement qualifié.

## Conséquences

- **Indépendance technique atteignable avant la reconnaissance juridique**. Tant que la racine Vina n'est pas inscrite
  dans une liste de confiance (Adobe AATL, eIDAS), Adobe Reader affiche « validité inconnue » chez un destinataire qui
  n'a pas importé la racine. Atténuations :
  - VinaSign Verify, public ;
  - publication de la racine et de ses empreintes ;
  - déploiement de la racine chez les organisations clientes ;
  - certificat de réalisation joint.

  C'est le **risque commercial principal** de cette décision. Il est porté au registre.
- **Promesse commerciale** : « signature et horodatage opérés de bout en bout par Vina, vérifiables avec des outils
  tiers ». Jamais « qualifiée » ni « reconnue » avant l'obtention formelle du statut (ADR-010 du document
  stratégique).
- **Nouvelles responsabilités d'exploitation** :
  - cérémonies de clés, double contrôle et rôles séparés (officier de sécurité, opérateur, auditeur) ;
  - surveillance du temps ;
  - publication des CRL ;
  - plan de compromission ;
  - CP, CPS, TSP et TSPS publiées.
- **Coûts** : l'achat des HSM, puis les audits annuels, remplacent les coûts unitaires des jetons et des certificats.
  Les ordres de grandeur sont au document stratégique, § 11.2 : HSM et infrastructure cryptographique de 150 000 à
  350 000 $, audits de 75 000 à 150 000 $. Ils sont à remplacer par des devis.
- **La démonstration OVH** abandonne l'ICP OpenSSL pour le service `confiance` en mode laboratoire (SoftHSM2), dès que
  le jalon T1 est atteint.
- **VS-ADR-003** reste valable pour le rôle d'opérateur de Vina et les niveaux de signature. Seules sa ligne
  « certificats émis par une autorité partenaire » et la TSA externe deviennent optionnelles.
