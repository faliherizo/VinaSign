# Politique d'horodatage de VinaSign Time (TSP)

| Métadonnée | Valeur |
|---|---|
| Code de publication | `ph-vinasign-time` |
| Version | 0.1 |
| Statut | **Projet — non en vigueur** |
| Date | 2026-12-06 |
| Identifiant (OID) de la politique | À attribuer sous le PEN IANA de Vina (jalon T0) |
| Variable de configuration | `VINASIGN_CONFIANCE_TSA_POLITIQUE` |
| Propriétaire | Comité de gestion des politiques de Vina IT Solution |
| Opérateur | Vina IT Solution |
| Déclaration des pratiques associée | [`dph-vinasign-time`](dph-vinasign-time.md) |
| Story | VS-200 (jalon T3) |

**Publication.** La version en vigueur est servie en PDF à `<adresse publique>/politiques/ph-vinasign-time.pdf`
(VS-175). Toute modification, même rédactionnelle, incrémente la version et ajoute une ligne à l'historique.

## Historique des versions

| Version | Date | Statut | Modifications | Approbation |
|---|---|---|---|---|
| 0.1 | 2026-12-06 | Projet | Première rédaction (VS-200) | Non approuvée |

---

## 1. Introduction

### 1.1 Objet

Ce document est la politique d'horodatage (*time-stamp policy*, TSP) de **VinaSign Time**, l'autorité d'horodatage
(TSA) opérée par Vina IT Solution. Il fixe les exigences que la TSA s'engage à respecter pour émettre des jetons
d'horodatage RFC 3161. La manière dont Vina y satisfait est décrite dans la déclaration des pratiques
[`dph-vinasign-time`](dph-vinasign-time.md) (TSPS).

La politique est **conçue selon ETSI EN 319 421** (exigences propres aux TSA) et **ETSI EN 319 401** (exigences
générales des prestataires de services de confiance). Elle ne revendique aucun statut réglementaire ni aucun résultat
d'audit : l'audit est un objectif (§ 9).

### 1.2 Périmètre

- Émission de jetons d'horodatage RFC 3161 sur HTTP par la route publique `POST /tsa` du service `confiance`.
- Gestion du cycle de vie des clés des unités d'horodatage (TSU).
- Synchronisation de l'horloge de la TSA avec UTC.

Hors périmètre : la gestion des certificats de l'ICP Vina, traitée par la politique de certification
[`pc-icp-vina`](pc-icp-vina.md) et sa déclaration des pratiques [`dpc-icp-vina`](dpc-icp-vina.md).

### 1.3 Références

| Référence | Objet |
|---|---|
| ETSI EN 319 421 | Exigences de politique et de sécurité des TSA |
| ETSI EN 319 422 | Profil du protocole d'horodatage et du certificat de TSA |
| ETSI EN 319 401 | Exigences générales des prestataires de services de confiance |
| RFC 3161, RFC 5816 | Protocole d'horodatage ; ESSCertIDv2 |
| RFC 5280 | Profil des certificats X.509 et des CRL |
| RFC 8915 | Network Time Security (NTS) |
| VS-ADR-010 | [Services de confiance opérés par Vina](../../adr/VS-ADR-010-services-de-confiance-operes-par-vina.md) |
| Feuille de route | [Confiance](../../architecture/09-Feuille-de-route-confiance.md) |
| CP / CPS de l'ICP | [`pc-icp-vina`](pc-icp-vina.md), [`dpc-icp-vina`](dpc-icp-vina.md) |
| Plan de compromission | [`plan-compromission`](../../exploitation/plan-compromission.md) (VS-206) |

## 2. Définitions et abréviations

| Terme | Définition |
|---|---|
| Autorité d'horodatage (TSA) | Entité qui émet des jetons d'horodatage : ici VinaSign Time, opérée par Vina |
| Unité d'horodatage (TSU) | Ensemble matériel et logiciel géré comme un tout, doté d'une seule clé de signature active à un instant |
| Jeton d'horodatage | Objet signé qui lie l'empreinte d'une donnée à un instant (RFC 3161, `TimeStampToken`) |
| Abonné | Entité qui demande des jetons à la TSA et s'engage sur leurs conditions d'usage |
| Partie utilisatrice | Entité qui se fie à un jeton |
| Exactitude | Écart maximal entre l'heure portée par le jeton et UTC, déclaré dans le jeton (champ `accuracy`) |
| Tolérance | Écart mesuré à UTC au-delà duquel la TSA refuse d'émettre |
| Période d'usage de la clé | Intervalle pendant lequel la clé d'une TSU signe ; il finit avant la fin de validité de son certificat |
| HSM | Module matériel de sécurité, accédé par PKCS#11 |
| NTS | Authentification des échanges NTP (RFC 8915) |
| PEN | Numéro d'entreprise privé attribué par l'IANA, racine des OID de Vina |
| UTC(k) | Réalisation locale d'UTC par un laboratoire national (pour le Canada : UTC(NRC)) |

## 3. Concepts généraux

### 3.1 Services d'horodatage

Le service comprend deux composantes :

- **la fourniture** : réception des demandes, contrôle, émission et renvoi du jeton ou d'un refus motivé ;
- **la gestion** : exploitation des TSU, gestion des clés, surveillance de l'horloge, journalisation, publication.

### 3.2 Autorité d'horodatage

Vina IT Solution est responsable de VinaSign Time dans son ensemble, y compris des composantes qu'elle n'opère pas
elle-même (matériel HSM, sources de temps). La TSA est déployée sur **deux sites**, chacun repli de l'autre, sans
coordination entre eux pour émettre.

### 3.3 Abonnés

| Abonné | Accès |
|---|---|
| Plateforme VinaSign | Abonné principal : signature, scellement et renouvellement des archives (VS-163, VS-194) |
| Applications clientes | Route d'horodatage à portée `horodatage`, avec quota par organisation (VS-165, à venir) |
| Outils de signature (pyHanko, Acrobat, OpenSSL) | Route publique `POST /tsa`, sans authentification |

### 3.4 Parties utilisatrices

Toute personne qui vérifie un document horodaté par VinaSign Time : destinataire, juge, auditeur, outil de
vérification (dont VinaSign Verify, VS-191).

### 3.5 Politique et pratiques

- **Cette politique (TSP)** dit *ce que* la TSA garantit.
- **La déclaration des pratiques (TSPS)** dit *comment* : composants, paramètres, procédures.
- En cas de contradiction, la TSP prévaut et la TSPS est corrigée.

## 4. Politique d'horodatage

### 4.1 Généralités

- La TSA émet des jetons signés par la clé d'une TSU conservée dans un HSM.
- Chaque jeton porte l'identifiant de cette politique.
- L'heure du jeton est traçable à UTC avec une **exactitude d'une seconde** ou mieux, déclarée dans le jeton.
- La TSA **refuse d'émettre** lorsqu'elle ne peut garantir cette exactitude.

### 4.2 Identification

| Élément | Valeur |
|---|---|
| Nom | Politique d'horodatage de VinaSign Time |
| OID | À fixer avant la version 1.0 (référence : jalon T0, PEN IANA de Vina) |
| Porté par | Champ `policy` de chaque jeton ; extension `certificatePolicies` du certificat de chaque TSU |
| Politique demandée par l'abonné | Acceptée si elle est absente ou égale à cet OID ; toute autre est refusée (`unacceptedPolicy`) |

Les arcs `2.25` et `2.999` sont exclus : les linters de certificats les refusent (spike VS-150).

L'opportunité de déclarer en plus l'identifiant de la politique ETSI de base (BTSP) est à fixer avant la version 1.0
(référence : VS-202, audit de préparation). Elle suppose que l'analyse d'écart l'ait justifiée.

### 4.3 Communauté d'usage et applicabilité

- **Usage prévu** : prouver l'existence d'une donnée à un instant. Cas typiques : signatures PAdES (B-T, B-LTA),
  renouvellement d'archives, ancrage du journal des opérations de confiance (VS-155).
- **Usage public** : tout tiers peut demander un jeton par `POST /tsa`. L'usage public est soumis aux mêmes conditions
  que celui des abonnés ; les quotas sont à fixer avant la version 1.0 (référence : VS-165).
- **Limite de la valeur probante** : la valeur juridique d'un jeton au Québec et au Canada est à établir par l'avis
  juridique (référence : VS-205). Aucune présomption légale n'est revendiquée.

### 4.4 Conformité

La TSA se réfère à cette politique en portant son OID dans chaque jeton. Elle fonde l'usage de cet OID sur :

- les exigences des § 6 et 7, mises en œuvre comme décrit dans la TSPS ;
- les contrôles automatisés qui les vérifient (§ 9.1) ;
- l'évaluation indépendante prévue (§ 9.2).

## 5. Obligations et responsabilités

### 5.1 Obligations de la TSA

La TSA s'engage à :

1. appliquer cette politique et sa TSPS à toutes ses TSU, sur les deux sites ;
2. n'émettre que sous les conditions du § 7.2, et refuser par une réponse du protocole RFC 3161 sinon ;
3. protéger la clé de chaque TSU dans un HSM, sans qu'elle en sorte jamais en clair ;
4. publier ses certificats, ses politiques et les moyens de vérifier ses jetons (§ 5.4) ;
5. tenir un journal intègre des événements de gestion (§ 8.7) ;
6. informer abonnés et parties utilisatrices d'une compromission ou d'une cessation (§ 8.9, § 8.10).

### 5.2 Obligations des abonnés

L'abonné s'engage à :

- demander les jetons avec un condensé **SHA-256, SHA-384 ou SHA-512** ; SHA-1 est refusé ;
- vérifier chaque réponse dès réception : statut, signature, empreinte, nonce s'il en a envoyé un, OID de politique ;
- ne pas transmettre d'extension dans la demande ;
- respecter les conditions d'usage et les quotas, une fois publiés.

### 5.3 Obligations des parties utilisatrices

Avant de se fier à un jeton, la partie utilisatrice :

1. vérifie la signature du jeton et la chaîne du certificat de la TSU jusqu'à la racine Vina publiée ;
2. vérifie que ce certificat porte le seul usage étendu `timeStamping`, marqué critique ;
3. vérifie le statut de ce certificat (CRL ou OCSP), à défaut de quoi elle en assume le risque ;
4. vérifie que le jeton porte l'OID de cette politique, et tient compte de l'exactitude déclarée ;
5. tient compte de l'état de l'art cryptographique au moment de la vérification (algorithmes, tailles de clé).

### 5.4 Information des parties utilisatrices

Sont publiés à l'adresse publique (VS-175) :

| Information | Adresse |
|---|---|
| Certificats des AC en ligne et de la racine | `<adresse publique>/ac/<code>.cer` |
| Empreintes SHA-256 des ancres | `<adresse publique>/ac/empreintes` |
| CRL | `<adresse publique>/crl/<code>.crl` |
| Cette politique et la TSPS | `<adresse publique>/politiques/<code>.pdf` |

### 5.5 Responsabilité, assurance et tarifs

| Sujet | Décision |
|---|---|
| Limites de responsabilité de Vina | À fixer avant la version 1.0 (référence : VS-205) |
| Assurance responsabilité professionnelle | À fixer avant la version 1.0 (référence : jalon T0) |
| Tarifs et facturation de l'usage | À fixer avant la version 1.0 (référence : VS-165) |
| Droit applicable et règlement des différends | À fixer avant la version 1.0 (référence : VS-205) |

## 6. Exigences sur les pratiques de la TSA

### 6.1 Évaluation des risques

La TSA tient une analyse de risques de son périmètre et la révise à chaque changement majeur. État : à faire
(référence : VS-201, jalon T3). Périodicité de révision : à fixer avant la version 1.0 (référence : VS-201).

### 6.2 Déclaration des pratiques

La TSA tient une TSPS qui :

- décrit comment chaque exigence de cette politique est satisfaite ;
- nomme les variables de configuration qui portent chaque paramètre ;
- est publiée, versionnée et approuvée par le comité de gestion des politiques ;
- est révisée à chaque modification de pratique, et à la périodicité du § 9.3.

### 6.3 Conditions générales

Les conditions générales destinées aux abonnés et aux parties utilisatrices reprennent les § 4.3, 5 et 8.7 de cette
politique. Leur rédaction est à fixer avant la version 1.0 (référence : VS-205).

### 6.4 Politique de sécurité de l'information

Le périmètre de la TSA relève du SMSI de Vina pour les services de confiance. La déclaration d'applicabilité est à
établir (référence : VS-201).

## 7. Exigences opérationnelles de la TSA

### 7.1 Gestion du cycle de vie des clés

#### 7.1.1 Génération

- La clé de chaque TSU est générée **dans un HSM**, sensible et non extractible.
- La génération est une opération sensible, sous double contrôle et consignée au journal des opérations.
- En production, le HSM est validé **FIPS 140-3 niveau 3**.
- Les algorithmes et tailles de clé suivent l'état de l'art ; ceux de la première TSU de production sont à fixer avant
  la version 1.0 (référence : VS-162, cérémonie de production).

#### 7.1.2 Protection de la clé privée

- La clé ne quitte jamais le HSM en clair ; la signature se fait dans le module.
- La partition du HSM qui porte les clés des TSU est réservée à cet usage.
- Les sauvegardes sont chiffrées par le HSM et leur restauration exige un quorum de personnes.

#### 7.1.3 Distribution du certificat

- Le certificat de chaque TSU est émis par l'AC émettrice en ligne **« Infrastructure »** de l'ICP Vina
  (VS-ADR-010), selon la CP [`pc-icp-vina`](pc-icp-vina.md). L'essai de laboratoire de la hiérarchie (VS-170) émet
  encore le certificat de TSA depuis l'AC « Signatures » : l'AC émettrice de production est à confirmer avant la
  version 1.0 (référence : VS-162, cérémonie de production).
- Profil (ETSI EN 319 422) : entité finale, usage de clé `digitalSignature` seul, usage étendu `timeStamping` seul et
  critique, extension `certificatePolicies` portant l'OID de cette politique.
- Le certificat est inclus dans le jeton quand l'abonné le demande (`certReq`), et publié avec sa chaîne.
- La TSU refuse de démarrer si son certificat ne respecte pas ce profil ou ne correspond pas à sa clé.

#### 7.1.4 Renouvellement de la clé

- La clé d'une TSU n'est utilisée que pendant sa **période d'usage**, plus courte que la validité de son certificat.
- Le renouvellement se fait **sans interruption** : une nouvelle TSU est mise en service avant la fin d'usage de
  l'ancienne, et chaque jeton émis reste vérifiable.

#### 7.1.5 Fin de vie de la clé

- Au-delà de sa période d'usage, la clé d'une TSU **ne signe plus**.
- Hors de toute période d'usage, la TSA refuse d'émettre (`systemFailure`).
- La clé est ensuite détruite dans le HSM, ou rendue inutilisable, sous double contrôle. La procédure de destruction
  est à fixer avant la version 1.0 (référence : VS-153, VS-206).

#### 7.1.6 Cycle de vie du matériel cryptographique

- Le HSM est reçu, installé et initialisé sous double contrôle ; scellés et numéros de série sont consignés.
- Son micrologiciel est le seul validé pour la certification FIPS du modèle retenu.
- Sa mise hors service suit la destruction des clés qu'il porte.

### 7.2 Horodatage

#### 7.2.1 Jeton d'horodatage

Chaque jeton :

- suit le protocole RFC 3161 et le profil ETSI EN 319 422 ;
- porte l'OID de cette politique ;
- porte un numéro de série unique, sans coordination entre sites ;
- porte l'heure UTC à la milliseconde et l'exactitude déclarée (1 s) ;
- reprend le nonce de la demande, s'il y en a un ;
- identifie le certificat de la TSU signataire (ESSCertIDv2) ;
- est signé par la clé d'une TSU en période d'usage.

Toute demande non satisfaite reçoit une **réponse de refus du protocole** portant le code d'échec RFC 3161 :

| Cause | Code |
|---|---|
| Condensé autre que SHA-256, SHA-384 ou SHA-512 | `badAlg` |
| Demande illisible, ou empreinte de longueur incorrecte | `badDataFormat` |
| Politique demandée différente | `unacceptedPolicy` |
| Extension présente dans la demande | `unacceptedExtension` |
| Écart à UTC inconnu ou hors tolérance | `timeNotAvailable` |
| Signature impossible, aucune TSU en période d'usage | `systemFailure` |

#### 7.2.2 Synchronisation avec UTC

- L'horloge de chaque TSU est synchronisée avec UTC par des **sources de temps authentifiées** (NTS), au moins trois,
  d'opérateurs indépendants.
- L'écart à UTC est **mesuré en continu**. Il n'est réputé connu qu'avec au moins trois sources retenues et un relevé
  récent.
- La **tolérance** d'émission ne dépasse jamais l'exactitude déclarée ; elle est de 100 ms.
- Quand l'écart est inconnu ou dépasse la tolérance, la TSA **refuse d'émettre** et une alerte est consignée au
  journal des opérations.
- Les secondes intercalaires sont gérées par le service de temps, sans retour en arrière de l'horloge.
- Les relevés de synchronisation sont conservés comme preuves.

### 7.3 Gestion et exploitation

#### 7.3.1 Organisation et sécurité

- Les rôles sont séparés : officier de sécurité, opérateur, auditeur.
- Les opérations sensibles exigent l'approbation d'une seconde personne habilitée.
- La TSA est un service distinct de la plateforme VinaSign : base, réseau et déployable propres.

#### 7.3.2 Gestion des actifs

Les actifs du périmètre (HSM, partitions, clés, certificats, hôtes, sources de temps, sauvegardes) sont inventoriés
et classés. L'inventaire est tenu dans le SMSI (référence : VS-201).

#### 7.3.3 Personnel

- Les titulaires des rôles de confiance sont nommés, formés et inscrits au registre des habilitations.
- Leur authentification est multifacteur.
- Les vérifications préalables à l'habilitation sont à fixer avant la version 1.0 (référence : VS-201, jalon T0).

#### 7.3.4 Sécurité physique et environnementale

- Les HSM sont hébergés dans des locaux à accès contrôlé, un par site ; les sauvegardes, dans des coffres.
- Les exigences détaillées des sites sont à fixer avant la version 1.0 (référence : VS-153, jalon T2).

#### 7.3.5 Sécurité de l'exploitation et du réseau

- Seules les routes publiques motivées sont exposées ; tout le reste exige un client authentifié en mTLS.
- Les changements de configuration sont consignés au journal des opérations.
- La capacité et la latence sont surveillées (§ 8.8 de la TSPS).

#### 7.3.6 Contrôle d'accès

- Accès en refus par défaut.
- Accès aux clés limité au service, par le PIN de sa partition, conservé au coffre de chaque site.
- Accès d'administration des HSM sous quorum.

### 7.4 Journalisation et preuves

La TSA conserve, de façon intègre :

- les événements du cycle de vie des clés et des certificats des TSU ;
- les relevés de synchronisation avec UTC, et chaque perte ou reprise de synchronisation ;
- les démarrages du service et les changements de configuration ;
- les opérations sensibles et leurs approbations.

| Sujet | Décision |
|---|---|
| Durée de conservation des journaux et des relevés | À fixer avant la version 1.0 (référence : VS-205, VS-202) |
| Registre des jetons émis (conservation, durée) | À fixer avant la version 1.0 (référence : VS-202, VS-205) |
| Ancrage du journal par un jeton de VinaSign Time | À réaliser (référence : VS-155) |

### 7.5 Continuité

- Deux sites, chacun capable de servir seul ; bascule par le DNS public.
- Objectif de disponibilité : 99,9 % pour l'ensemble des deux sites.
- Essai de bascule semestriel, et avant toute mise en production majeure.

### 7.6 Compromission

En cas de compromission, ou de suspicion de compromission, de la clé d'une TSU, ou de perte de traçabilité à UTC :

1. la TSU concernée cesse d'émettre ;
2. son certificat est révoqué selon la CP de l'ICP ;
3. les abonnés et les parties utilisatrices sont informés, avec la période des jetons concernés ;
4. le plan de compromission [`plan-compromission`](../../exploitation/plan-compromission.md) s'applique.

### 7.7 Cessation d'activité

Avant toute cessation, la TSA :

- informe abonnés et parties utilisatrices avec un préavis ;
- cesse d'émettre et révoque les certificats des TSU ;
- détruit les clés privées des TSU ;
- transfère la conservation des journaux et des preuves de synchronisation à une entité désignée.

Le plan de cessation, le préavis et l'entité de conservation sont à fixer avant la version 1.0 (référence : VS-200,
jalon T3).

## 8. Disponibilité et performance

| Objectif | Valeur |
|---|---|
| Disponibilité de la TSA, deux sites | 99,9 % |
| Latence P95 à 50 requêtes/s par site | ≤ 300 ms |
| Latence P99 à 50 requêtes/s par site | ≤ 600 ms |
| Taux d'erreur | < 0,1 % |

Ces objectifs sont des cibles d'exploitation. Leur mesure sur la pré-production à deux sites reste à faire (VS-164).

## 9. Conformité

### 9.1 Contrôles internes

Les exigences des § 7.1 et 7.2 sont vérifiées à chaque construction par des tests automatisés et des scénarios BDD.
Chaque jeton d'essai est aussi vérifié par un outil indépendant (OpenSSL). La TSPS (§ 10) donne le détail.

### 9.2 Évaluation indépendante

| Étape | État | Référence |
|---|---|---|
| Audit de préparation (WebTrust for CAs, ETSI EN 319 401), analyse d'écart | Prévu, jalon T3 | VS-202 |
| Audit ponctuel, puis sur une période d'au moins six mois | Prévu, jalon T4 | VS-203 |

Aucun audit n'a été réalisé à la date de cette version.

### 9.3 Révision de la politique

- Révision à chaque changement de pratique, d'algorithme ou de sources de temps ; périodicité de révision : à fixer
  avant la version 1.0 (référence : VS-202).
- Toute modification incrémente la version, est approuvée par le comité de gestion des politiques et est publiée
  (VS-175) avant d'entrer en vigueur.
- La règle d'attribution d'un nouvel OID quand une modification change les garanties données aux parties
  utilisatrices est à fixer avant la version 1.0 (référence : jalon T0, PEN IANA de Vina).
