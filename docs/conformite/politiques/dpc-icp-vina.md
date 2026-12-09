# Déclaration des pratiques de certification de l'ICP de Vina IT Solution

| Métadonnée | Valeur |
|---|---|
| Code de publication | `dpc-icp-vina` |
| Version | 0.1 |
| Statut | **Projet — non en vigueur** |
| Date | 2026-12-06 |
| OID de la politique mise en œuvre | À attribuer sous le PEN IANA de Vina (jalon T0) |
| Propriétaire | Comité de gestion des politiques de Vina |
| Story | VS-200 |
| Politique mise en œuvre | [Politique de certification](pc-icp-vina.md) (`pc-icp-vina`, version 0.1) |

## Historique des versions

| Version | Date | Statut | Changement |
|---|---|---|---|
| 0.1 | 2026-12-06 | Projet — non en vigueur | Première rédaction, selon la structure RFC 3647 ; pratiques relevées dans le code et la configuration du service `confiance` |

- La version en vigueur est publiée en PDF à `<adresse publique>/politiques/dpc-icp-vina.pdf` (VS-175).
- Toute modification, même rédactionnelle, incrémente la version et ajoute une ligne à l'historique.

### Conventions de lecture

- Chaque section répond à la section de même numéro de la PC. Une exigence n'est pas répétée : la DPC dit comment
  elle est satisfaite.
- Les durées sont notées en ISO 8601 (`P365D` : 365 jours ; `PT4H` : 4 heures), comme dans la configuration.
- Une valeur suivie de « (configurable) » est la valeur par défaut de `confiance/src/main/resources/application.yml` ;
  la valeur de production est celle déclarée par l'environnement du déploiement, consignée au journal au démarrage
  (`configuration-modifiee`, `service-demarre`).
- « Vérifié par » renvoie à l'essai automatisé ou au scénario BDD qui prouve la pratique.

---

## 1. Introduction

### 1.1 Présentation générale

- L'ICP est mise en œuvre par le service **`confiance`** de VinaSign : un déployable distinct de la plateforme (Java 21,
  Spring Boot, Bouncy Castle, PKCS#11), avec son propre schéma de base (`confiance`) et son réseau isolé
  ([VS-ADR-010](../../adr/VS-ADR-010-services-de-confiance-operes-par-vina.md)).
- Contextes du service et pratique qu'ils portent :

| Contexte | Pratique |
|---|---|
| `autorite` | Profils, émission des certificats, CRL, points de publication |
| `enregistrement` | Autorité d'enregistrement (VS-172) |
| `statut` | Registre des certificats émis, répondeur OCSP (VS-180) |
| `controle` | Double contrôle des opérations sensibles, révocation et suspension (VS-156, VS-174) |
| `ceremonie` | Cérémonies de la racine (VS-154) |
| `journal` | Journal des opérations chaîné (VS-155) |
| `exploitation` | Sondes du statut (VS-182) |
| `horodatage` | VinaSign Time (régi par la TSP et la TSPS, hors de la présente DPC) |

- **Aucun audit n'a été réalisé.** Les pratiques décrites sont vérifiées par les essais du dépôt, non par un auditeur.

### 1.2 Nom et identification du document

| Élément | Valeur |
|---|---|
| Titre | Déclaration des pratiques de certification de l'ICP de Vina IT Solution |
| Code | `dpc-icp-vina` |
| OID | La DPC n'a pas d'OID propre ; elle met en œuvre l'OID de la PC, à attribuer (T0) |

L'OID est inscrit par la variable `VINASIGN_CONFIANCE_AC_POLITIQUE` dans les profils `ac-emettrice` et
`cachet-organisation`. Elle n'a aucune valeur par défaut : tant qu'elle est vide, aucun OID n'est porté.

### 1.3 Participants de l'ICP

#### 1.3.1 Autorités de certification

| AC | Code | Nom distinctif (gabarit de cérémonie) | Clé | Condensat | Hébergement |
|---|---|---|---|---|---|
| Racine | `racine` | `CN=Racine Vina,O=Vina IT Solution,C=CA` | ECDSA P-384 | SHA-384 | HSM hors ligne, coffre |
| AC « Signatures » | `signatures` | `CN=AC Signatures Vina,O=Vina IT Solution,C=CA` | ECDSA P-256 | SHA-256 | Partition `ac` des HSM en ligne |
| AC « Infrastructure » | `infrastructure` | `CN=AC Infrastructure Vina,O=Vina IT Solution,C=CA` | RSA 3072 | SHA-256 | Partition `ac` des HSM en ligne |

- Source : `infra/ceremonie/creation-racine.exemple.json` et `HierarchieAcTest` (VS-170). Les noms définitifs sont
  ceux du script de la cérémonie de production.
- La racine n'est **jamais** déclarée au service en ligne : aucune variable ne lui donne de module ni de PIN.
- Les AC en ligne sont déclarées par l'environnement du déploiement.

#### 1.3.2 Autorité d'enregistrement

- Contexte `enregistrement`, opéré par des personnes habilitées au rôle `operateur-enregistrement`.
- La plateforme dépose la demande (route interne, mTLS) ; un opérateur décide.
- Profils admissibles par AC : `vinasign.confiance.enregistrement.admissibles`, déclarés par l'environnement (ex.
  `signatures: [cachet-organisation]`). **Aucun par défaut** : sans déclaration, toute demande est refusée. Un profil
  d'AC, de TSA ou de délégué OCSP n'y est jamais admis (refus 422).

#### 1.3.3 Abonnés

- Organisations clientes, pour leur cachet (profil `cachet-organisation`, AC `signatures`).
- Vina, pour la TSA (AC `infrastructure`) et les délégués OCSP (un par AC en ligne, émis par cette AC).

#### 1.3.4 Parties utilisatrices

- Elles obtiennent la racine et son empreinte à `<adresse publique>/ac/racine.cer` et `<adresse publique>/ac/empreintes`.
- VinaSign Verify ne fait confiance qu'à la **liste de confiance VinaSign** versionnée, jamais au magasin de
  certificats de la JVM (VS-190).

#### 1.3.5 Autres participants

- La plateforme VinaSign est le seul client du connecteur interne. Elle est authentifiée en mTLS (`client-auth: need`)
  et doit figurer dans `vinasign.confiance.exposition.clients-autorises`. Un client de la même AC hors de cette liste
  reçoit 403 (`ExpositionTest`).

### 1.4 Usage des certificats

#### 1.4.1 Usages permis

Les usages de la PC sont imposés par les profils `vinasign.confiance.autorite.profils` :

| Profil | `usages` | `usages-etendus` | Autres attributs |
|---|---|---|---|
| `racine` | signature-certificat, signature-crl | — | `autorite: true`, `longueur-chemin: 1` |
| `ac-emettrice` | signature-certificat, signature-crl | — | `autorite: true`, `longueur-chemin: 0`, politique |
| `cachet-organisation` | signature-numerique, non-repudiation | — | politique |
| `tsa` | signature-numerique | `1.3.6.1.5.5.7.3.8` (timeStamping) | `usage-etendu-critique: true`, politique de la TSA |
| `delegue-ocsp` | signature-numerique | `1.3.6.1.5.5.7.3.9` (OCSPSigning) | `ocsp-sans-verification: true` |

Le domaine (`ProfilCertificat`) **refuse de démarrer** sur un profil incohérent : une AC sans `signature-certificat`,
une entité finale qui signerait des certificats, une TSA avec un autre usage, `ocsp-nocheck` hors du délégué OCSP.

#### 1.4.2 Usages interdits

Les usages interdits de la PC le sont par construction : aucun profil ne porte `serverAuth`, `clientAuth`,
`codeSigning`, `emailProtection` ni `keyEncipherment`. Les certificats mTLS internes ne relèvent pas de cette ICP.

### 1.5 Gestion de la politique

| Section | Pratique |
|---|---|
| 1.5.1 Organisme responsable | Comité de gestion des politiques de Vina ; composition à fixer au jalon T0 (nomination des rôles) |
| 1.5.2 Contact | À fixer avant la version 1.0 (jalon T1 : nom de publication et frontal public) |
| 1.5.3 Conformité de la DPC | Le comité confronte chaque section de la DPC à la PC avant publication |

#### 1.5.4 Procédure d'approbation et de publication

1. Rédaction dans le dépôt (`docs/conformite/politiques/`), revue et approbation par le comité.
2. Incrément de version et ligne d'historique.
3. Production du PDF, déposé sous la clé `politiques.dpc-icp-vina` de la configuration de publication.
4. Le service refuse de démarrer si le fichier n'est pas un PDF (en-tête `%PDF-` exigé, `ConsulterPublications`).

### 1.6 Définitions et acronymes

Ceux de la PC, 1.6, et :

| Terme | Définition |
|---|---|
| Opération sensible | Opération proposée puis approuvée selon sa nature, au référentiel `nature_operation_sensible` |
| Registre des certificats émis | Table `certificat_emis` : source unique du statut OCSP et des CRL |
| Répétition à blanc | Cérémonie jouée sur SoftHSM2 avec le script et les participants de la production |
| Procès-verbal | Texte canonique d'une cérémonie, signé en CMS détaché par la clé de la racine |

---

## 2. Publication et diffusion

### 2.1 Dépôts

Le service publie lui-même par son connecteur public (`VINASIGN_CONFIANCE_PORT_PUBLIC`, 8080 par défaut), limité aux
routes annotées `@RoutePublique` et motivées dans `securite/donnees/surface-publique-confiance.json`
(`SurfacePubliqueTest`). Toute autre route y répond 404.

| Route publique | Contenu |
|---|---|
| `GET /ac/{code}.cer` | Certificat d'AC en DER (AC en ligne et racine) |
| `GET /ac/empreintes` | Empreinte SHA-256 de chaque ancre |
| `GET /crl/{code}.crl` | Dernière CRL de l'AC (`application/pkix-crl`, `no-cache`) ; 404 pour une AC sans CRL |
| `POST /ocsp`, `GET /ocsp/{base64}` | Répondeur OCSP |
| `GET /politiques/{code}.pdf` | PC, DPC et autres politiques |
| `GET /sante/statut` | Bilan des sondes du statut (503 en alerte, sans cause) |
| `POST /tsa` | Horodatage (régi par la TSP) |

### 2.2 Publication des informations

- `PointsDePublication` dérive de `vinasign.confiance.publication.adresse` (`VINASIGN_CONFIANCE_ADRESSE_PUBLIQUE`) les
  adresses `<adresse>/ac/<code>.cer` (AIA) et `<adresse>/crl/<code>.crl` (CDP) portées par chaque certificat émis.
- L'adresse est refusée si elle n'est pas en `http://` sur un nom de domaine complet (ni `localhost`, ni adresse IP).
  Sans adresse configurée, aucun certificat ne porte d'AIA ni de CDP : la production exige donc l'adresse.
- Les codes d'AC sont contraints (minuscules, chiffres, tirets).
- La racine hors ligne est publiée depuis un fichier PEM (`certificats.racine`), jamais depuis sa clé.
- `PublicationIntegreTest` vérifie que l'AIA et le CDP d'un certificat émis sont résolus par le service lui-même.

### 2.3 Moment et fréquence de publication

| Objet | Pratique |
|---|---|
| Certificats des AC | Déposés après la cérémonie qui les produit |
| CRL des AC en ligne | Chaque instance vérifie toutes les `PT5M` (configurable, `VINASIGN_CONFIANCE_CRL_VERIFICATION`) si une CRL est due, selon la cadence de l'AC (4.9.7) |
| CRL d'urgence | Publiée aussitôt après une révocation, une suspension ou une levée (4.9.7) |
| CRL de la racine | En cérémonie semestrielle (`crl-semestrielle.exemple.json`), validité `P183D` dans le gabarit |
| Statut OCSP | Lu à chaque requête dans le registre : effet immédiat |
| Politiques | À chaque version approuvée |

### 2.4 Contrôle d'accès

- Connecteur public : lecture seule, sans authentification, routes ci-dessus seulement.
- Connecteur interne (`VINASIGN_CONFIANCE_PORT_INTERNE`, 8443 par défaut) : TLS avec certificat client exigé, liste de
  clients autorisés. Sans certificat ou avec une AC étrangère, la poignée de main TLS échoue.

---

## 3. Identification et authentification

### 3.1 Nommage

#### 3.1.1 à 3.1.5 Noms des cachets

- Nom distinctif construit par la plateforme (`SujetCachet`) :
  `CN=<nom vérifié>,O=<nom vérifié>,SERIALNUMBER=<identifiant VinaSign de l'organisation>`.
- Le nom est échappé selon la RFC 4514, § 2.4 : une virgule, un signe égal ou un `#` initial ne peut pas ajouter
  d'attribut.
- CN et O sont tronqués à 64 caractères (borne X.520), sans couper un caractère ; `SERIALNUMBER` reste
  l'identification exacte et garantit l'unicité.
- Profil ETSI EN 319 412-3 complet (dont `organizationIdentifier`) : à fixer avant la version 1.0 (référence : VS-171,
  contrôle `lint_etsi_cert`).

#### 3.1.6 Marques de commerce

Aucune vérification de marque n'est faite par l'AE.

### 3.2 Validation initiale de l'identité

#### 3.2.1 Preuve de possession

- La demande PKCS#10 est signée par la clé du cachet, générée dans le HSM ; l'AE vérifie la signature.
- En cérémonie, une AC subordonnée n'est signée que sur une demande signée par sa propre clé ; l'outil refuse sinon.

#### 3.2.2 Identité d'une organisation

Chaîne effective de vérification, dans l'ordre :

1. **Inscription** sur la plateforme (`POST /signup`) en politique `production` : confirmation par lien (jeton de
   256 bits, valable 24 h).
2. **Contrôle du domaine** : enregistrement DNS TXT `_vinasign-verification.<domaine>` prouvé (VS-122).
3. **Validation de l'inscription** par un administrateur de la plateforme ; cette validation déclenche la demande de
   cachet en son nom (VS-171).
4. **Dépôt** de la demande auprès de l'AE par la plateforme, en mTLS ; consigné `demande-certificat-deposee`.
5. **Décision** par un opérateur d'enregistrement **distinct du déposant** (contrainte du domaine et de la base ; le
   déposant reçoit 403). Consignée `demande-certificat-approuvee` ou `demande-certificat-refusee`.

Pièces justificatives exigées (registre des entreprises, mandat du représentant) et liste de contrôle de
l'opérateur : **à fixer avant la version 1.0 (référence : VS-172, avis VS-205)**.

#### 3.2.3 à 3.2.6 Autres points

| Section | Pratique |
|---|---|
| 3.2.3 Personne physique | Aucune : pas de certificat individuel en version 0.1 (VS-173) |
| 3.2.4 Informations non vérifiées | Aucune : le sujet ne contient que le nom vérifié et l'identifiant VinaSign |
| 3.2.5 Autorité du demandeur | Le déclencheur est l'administrateur qui valide l'inscription, et l'approbateur un opérateur d'enregistrement distinct ; les deux rôles ne sont accordés qu'après une authentification multifacteur (référentiel `role-portail`) |
| 3.2.6 Interopérabilité | Aucune stipulation |

### 3.3 Renouvellement de clé

- La plateforme demande un nouveau cachet `P30D` avant l'échéance (configurable, `VINASIGN_CACHETS_RENOUVELLEMENT`),
  avec une nouvelle clé, en vérifiant l'échéance toutes les `PT5M` (`VINASIGN_CACHETS_INTERVALLE`).
- La demande suit le chemin 3.2.2, étapes 4 et 5.
- Une alerte est levée à `P7D` de l'échéance (`VINASIGN_CACHETS_ALERTE`, métrique `vinasign.cachets.alertes`).
- Après révocation : nouvelle demande complète.
- Le nouveau cachet signe pour l'organisation dès son émission, sans attendre l'échéance de l'ancien : la plateforme
  emploie toujours le cachet émis non expiré qui expire le plus tard. La chaîne de l'AC jointe à chaque signature est
  configurée par `VINASIGN_CACHETS_CHAINE_AUTORITE`.

### 3.4 Demande de révocation

- À l'initiative de Vina : proposition par un officier de sécurité, approbation par un second (4.9.3).
- À l'initiative d'une organisation : par la plateforme, qui la transmet aux officiers de sécurité. Le parcours dans
  le portail est à fixer avant la version 1.0 (référence : VS-171, VS-174).

---

## 4. Exigences opérationnelles sur le cycle de vie des certificats

### 4.1 Demande

- Corps de la demande : profil, AC visée, demande PKCS#10. Le profil doit être admissible pour l'AC (1.3.2).
- Machine d'états d'une demande : `en-attente` → `approuvee` ou `refusee`. Une demande décidée ne se décide plus
  (mise à jour conditionnelle ; 409 sinon).

### 4.2 Traitement

#### 4.2.1 Vérifications

Selon 3.2.2.

#### 4.2.2 Refus

Motif obligatoire, pris au référentiel `motif_refus_enregistrement` (contrainte en base : un refus a un motif, une
approbation n'en a pas). Valeurs initiales :

| Code | Libellé |
|---|---|
| `identite-non-verifiee` | Identité de l'organisation non vérifiée |
| `pieces-insuffisantes` | Pièces justificatives insuffisantes |
| `sujet-incorrect` | Sujet du certificat incorrect |
| `organisation-inadmissible` | Organisation non admissible |
| `demande-en-double` | Demande en double |

Un motif hors référentiel est refusé (422). Un motif ajouté en base est accepté sans redéploiement.

#### 4.2.3 Délai

À fixer avant la version 1.0 (référence : VS-172).

### 4.3 Émission

Séquence de `EmettreCertificat` :

1. L'émettrice doit être une AC en cours de validité ; la longueur de chemin est respectée.
2. La validité demandée est **refusée** si elle dépasse celle de l'émettrice (jamais tronquée).
3. Numéro de série **aléatoire de 127 bits**.
4. Signature dans le HSM (Bouncy Castle, clé PKCS#11).
5. Inscription au registre `certificat_emis` (numéro unique par AC).
6. Consignation `certificat-emis` au journal, sans le sujet.
7. Remise du certificat à la plateforme, qui l'installe auprès de la clé.

Vérifié par : `HierarchieAcTest` (chemins validés par le validateur PKIX du JDK, pkilint sans erreur),
`enregistrement/01-approbation-des-demandes.feature`.

### 4.4 à 4.8 Acceptation, usage, renouvellement, modification

| Section | Pratique |
|---|---|
| 4.4 Acceptation | Installation du certificat par la plateforme auprès de la clé du cachet ; aucune autre publication |
| 4.5 Usage | Clés de cachet utilisées par la plateforme seulement, au scellement des documents et empreintes de l'organisation (VS-157) ; les parties utilisatrices disposent de l'OCSP, des CRL et de VinaSign Verify |
| 4.6 Renouvellement sans changement de clé | Non pratiqué |
| 4.7 Renouvellement avec changement de clé | Voir 3.3 |
| 4.8 Modification | Non pratiquée : nouveau cachet, puis révocation de l'ancien (`remplace` ou `changement-affiliation`) |

### 4.9 Révocation et suspension

#### 4.9.1 Motifs

Référentiel `motif_revocation_certificat` (RFC 5280, § 5.3.1), chaque motif avec son code `CRLReason` :

| Code | Libellé | Code CRL |
|---|---|---:|
| `non-specifie` | Non spécifié | 0 |
| `compromission-cle` | Compromission de la clé | 1 |
| `compromission-ac` | Compromission de l'AC | 2 |
| `changement-affiliation` | Changement d'affiliation | 3 |
| `remplace` | Remplacé | 4 |
| `cessation-activite` | Cessation d'activité | 5 |
| `suspension` | Suspension | 6 |
| `privilege-retire` | Privilège retiré | 9 |

La base impose qu'un certificat révoqué ait une date et un motif, et qu'un certificat en vigueur n'en ait aucun.

#### 4.9.2 et 4.9.3 Procédure

Par le contexte `controle` (API interne `/interne/v1/controle/operations`). Natures au référentiel
`nature_operation_sensible` :

| Nature | Rôle requis | Personnes | Délai d'approbation |
|---|---|---:|---|
| `revocation-certificat` | `officier-securite` | 2 | `PT24H` |
| `suspension-certificat` | `officier-securite` | 1 | `PT1H` |
| `levee-suspension` | `officier-securite` | 2 | `PT24H` |

- Étapes d'une opération : `proposee` → `approuvee` ou `rejetee`.
- Approbation : par une seconde personne, **distincte du proposeur**, du rôle requis, habilitée et dans le délai.
  Le proposeur ou un auditeur qui approuve reçoit 403.
- Exécution à l'approbation ; si l'exécution échoue, l'approbation est annulée.
- Une proposition rejetée n'a aucun effet.
- Chaque étape est consignée (`operation-sensible-proposee`, `-approuvee`, `-rejetee`, `statut-certificat-change`).

Vérifié par : `controle/01-double-controle-et-revocation.feature`.

#### 4.9.4 Délai de grâce

Aucun.

#### 4.9.5 Délai de traitement

- L'approbation inscrit la révocation au registre : l'OCSP la reflète **dès la requête suivante**.
- Délai de décision sur la demande d'un abonné : à fixer avant la version 1.0 (référence : VS-174).

#### 4.9.6 Vérification par la partie utilisatrice

VinaSign Verify vérifie le statut et ne reconnaît qu'une chaîne menant à une ancre active de la liste de confiance.

#### 4.9.7 Fréquence des CRL

- Chaque AC en ligne a sa cadence, sous `vinasign.confiance.crl.autorites.<code>` : `periode` (intervalle d'émission)
  et `validite` (écart entre `thisUpdate` et `nextUpdate`). Le domaine (`PolitiqueCrl`) exige `validite` strictement
  supérieure à `periode` : il n'y a **aucun trou** entre deux CRL.
- Une cadence déclarée pour une AC hors ligne empêche le démarrage.
- Valeurs de production de `periode` et `validite` : **à fixer avant la version 1.0 (référence : VS-181)**. La
  configuration n'en donne que des exemples (`PT12H`, `P7D`), sans valeur par défaut.
- Après chaque révocation, suspension ou levée : CRL d'urgence aussitôt.
- Racine : CRL signée en cérémonie semestrielle, validité `P183D` dans le gabarit.

#### 4.9.8 Latence et robustesse des CRL

- Numéro (`cRLNumber`) strictement croissant à partir de 1.
- **Horloge revenue en arrière** : la publication est suspendue plutôt que de produire une CRL antérieure à sa
  devancière.
- Plusieurs instances : l'archive `crl_publiee` (ajout seulement, clé AC + numéro) n'accepte qu'une CRL par numéro ;
  l'instance perdante s'efface sans erreur.
- CRL d'urgence en échec : consignée `crl-urgente-differee`, publiée au cycle périodique suivant.
- Chaque CRL est signée dans le HSM, archivée, puis consignée `crl-publiee`.

Vérifié par : `autorite/02-listes-de-revocation.feature` (`openssl crl -verify`), `HierarchieAcTest` (pkilint
`lint_crl` sans erreur).

#### 4.9.9 et 4.9.10 OCSP

| Paramètre | Pratique |
|---|---|
| Norme | RFC 6960 ; requêtes POST et GET (base64, `%2F` décodé sur le seul connecteur public) |
| Signataire | Délégué OCSP par AC en ligne (profil `delegue-ocsp`, clé en partition `ocsp`) ; vérifié au démarrage : émis par l'AC, `OCSPSigning`, concordance avec la clé du module |
| `responderID` | Par clé ; certificat du délégué joint |
| Validité d'une réponse | `PT4H` (configurable, `VINASIGN_CONFIANCE_OCSP_VALIDITE`) ; le domaine borne entre une minute et dix jours |
| Questions par requête | 10 au plus, toutes pour une même AC servie ; sinon `unauthorized` |
| Taille de requête | 4 096 octets au plus |
| Numéro absent du registre | `unknown`, jamais `good` |
| Nonce | Repris (RFC 8954) ; longueur de 1 à 32 octets, sinon `malformedRequest` |
| AC sans délégué déclaré | `unauthorized` |
| Module indisponible | `internalError` |
| Haute disponibilité | Sans état ; plusieurs instances derrière l'équilibreur, le registre en base étant la seule source |

Vérifié par : `statut/01-repondeur-ocsp.feature` (`openssl ocsp`).

#### 4.9.11 Autres formes

Aucune stipulation.

#### 4.9.12 Compromission de clé

Motif `compromission-cle` ; suspension d'urgence d'abord si la compromission reste à confirmer. Pour une clé d'AC :
5.7.

#### 4.9.13 à 4.9.15 Suspension

- Proposée par un officier de sécurité seul, effective **à la proposition** : registre à `suspension` (code CRL 6) et
  CRL d'urgence.
- Levée : deux officiers distincts ; le certificat redevient en vigueur et quitte la CRL suivante.

#### 4.9.16 Durée maximale de suspension

Aucune limite n'est appliquée par le service. À fixer avant la version 1.0 (référence : VS-174).

### 4.10 Services de statut

- Sondes synthétiques (VS-182) : par l'adresse publique, pour chaque AC en ligne, lecture de la CRL (signature
  vérifiée) et requête OCSP (réponse signée par le délégué, sur le certificat demandé, bonne).

| Paramètre des sondes | Valeur (configurable) |
|---|---|
| Premier passage | `PT30S` après le démarrage |
| Intervalle | `PT1M` |
| Préavis d'échéance | `PT2H` avant le `nextUpdate` annoncé |
| Délai d'une requête | `PT5S` |

- Verdicts : sain, à échéance, expiré, échec. Toute alerte est consignée `statut-sonde-alerte` et remontée par la
  supervision (`infra/supervision/`).
- Essai de bascule semestriel : le site B sert seul la TSA, l'OCSP et les CRL quand A est coupé
  ([hsm-production](../../exploitation/hsm-production.md), § 5).
- Objectif chiffré de disponibilité : à fixer avant la version 1.0 (référence : `perf/SLI-SLO-SLA.md`, VS-182).

### 4.11 Fin d'abonnement

Révocation du cachet (`changement-affiliation` ou `cessation-activite`) à la fermeture de l'organisation. Le
déclenchement automatique depuis la plateforme est à fixer avant la version 1.0 (référence : VS-171).

### 4.12 Séquestre

Aucun séquestre. Les gabarits de module imposent `CKA_EXTRACTABLE=false`.

---

## 5. Contrôles physiques, procéduraux et du personnel

### 5.1 Contrôles physiques

| Élément | Pratique |
|---|---|
| HSM en ligne | Deux HSM réseau, un par site (A et B), même modèle et même micrologiciel validé FIPS |
| Réception | Sous double contrôle ; numéros de série et intégrité des scellés consignés |
| HSM de la racine | Hors ligne, en coffre, sous scellés numérotés levés et remis en cérémonie |
| Copies de sauvegarde | Coffre de chaque site ; copie croisée sur l'autre site ; copie de la racine au coffre hors site |
| Archives | Stockage objet à verrou WORM sur deux sites, copie hebdomadaire chiffrée hors site |

Localisation des sites, contrôle d'accès physique, protection électrique, incendie et eau, destruction des supports :
**à fixer avant la version 1.0 (référence : VS-153, VS-201)**.

### 5.2 Contrôles procéduraux

#### 5.2.1 Rôles de confiance

- Rôles en ligne au référentiel `role_operateur_confiance` : `officier-securite`, `operateur-enregistrement`,
  `auditeur`.
- Habilitations au registre `habilitation_operateur` : la personne est désignée par l'identifiant opaque transmis par
  la plateforme ; les habilitations sont attribuées hors ligne, sous double contrôle de cérémonie.
- Rôles de cérémonie (fichier de participants) : `maitre-de-ceremonie`, `officier-securite`, `temoin`. Les noms réels
  ne sont jamais versionnés.
- Rôles HSM : un crypto-officier par partition et par site ; porteurs des cartes du quorum d'administration.

#### 5.2.2 Nombre de personnes par tâche

| Tâche | Pratique effective | Contrôle |
|---|---|---|
| Révocation, levée | 2 officiers distincts | Référentiel + domaine `controle` |
| Suspension d'urgence | 1 officier | Référentiel |
| Décision d'enregistrement | Opérateur ≠ déposant | Domaine + contrainte en base |
| Étape de cérémonie | Exécutant + témoin distinct ; attestation refusée redemandée trois fois au plus, action jamais rejouée | `CeremonieCli` |
| Administration HSM | Quorum M de N (par exemple 3 de 5, valeur définitive à T0) | Matériel |
| Sauvegarde, restauration HSM | Même quorum ; une personne seule ne peut ni sauvegarder ni restaurer | Matériel |

#### 5.2.3 Authentification

- Personnes : identifiant opaque transmis par la plateforme ; MFA exigée pour les rôles de confiance (VS-156), à
  livrer côté plateforme (reste de VS-171).
- Systèmes : mTLS entre plateforme et service.
- Modules : PIN de partition au coffre (`confiance-ac-pin`, `confiance-tsa-pin`, `confiance-ocsp-pin`), jamais dans un
  fichier ni un journal ; PIN de la racine saisi à la console, jamais en argument ni en variable.

#### 5.2.4 Séparation des tâches

- Le témoin n'exécute aucune étape (refus de l'outil).
- Le déposant d'une demande ne la décide pas ; le proposeur d'une opération ne l'approuve pas.
- L'auditeur ne peut approuver aucune opération (403).
- Cumul de rôles interdit pour une même personne : liste à fixer avant la version 1.0 (référence : VS-201).

### 5.3 Contrôles du personnel

- Titulaires nommés par la direction au jalon T0 (architecte sécurité et ICP, officiers de sécurité, opérateurs,
  auditeur interne).
- Liste nominative des porteurs de cartes tenue hors du dépôt.
- Vérification des antécédents, formation initiale et continue, fréquence de rotation, sanctions, contrats : **à fixer
  avant la version 1.0 (référence : VS-201)**.

### 5.4 Journalisation d'audit

#### 5.4.1 Événements consignés

Référentiel `type_operation_confiance` (un code inconnu est refusé ; un code ajouté en base est accepté sans
redéploiement) :

| Code | Événement |
|---|---|
| `service-demarre` | Démarrage d'une instance |
| `configuration-modifiee` | Changement de configuration |
| `cle-generee` | Clé générée dans le module |
| `certificat-emis` | Certificat émis |
| `revocation-confirmee` | Révocation confirmée |
| `crl-publiee` | CRL publiée |
| `crl-urgente-differee` | CRL d'urgence reportée à la publication périodique |
| `horloge-hors-tolerance` | Horloge de la TSA hors tolérance |
| `demande-certificat-deposee`, `-approuvee`, `-refusee` | Cycle d'une demande |
| `operation-sensible-proposee`, `-approuvee`, `-rejetee` | Double contrôle |
| `statut-certificat-change` | Révocation, suspension, levée |
| `statut-sonde-alerte` | Alerte d'une sonde CRL ou OCSP |

Chaque entrée porte le type, l'acteur, l'objet et des détails contraints : ni courriel, ni texte libre, ni sujet de
certificat. Une valeur interdite est refusée sans être recopiée dans le message d'erreur.

#### 5.4.2 à 5.4.4 Intégrité et revue

- **Chaînage** : chaque entrée est scellée par une empreinte SHA-256 qui inclut celle de la précédente
  (`Entree`, `VerificationChaine`). Une entrée modifiée, retirée ou rescellée hors chaîne est détectée à son rang.
- **Ajout seulement** : un déclencheur PostgreSQL refuse `UPDATE`, `DELETE` et `TRUNCATE`. Le rôle applicatif sans
  `UPDATE` ni `DELETE` est à appliquer au provisionnement (jalon T1).
- **Concurrence** : un conflit de rang est relancé ; échec franc au-delà de 5 essais.
- **Export et vérification** : `GET /interne/v1/journal` (mTLS), vérification page par page ; un extrait est
  vérifiable depuis sa première entrée par un vérificateur indépendant (`JournalIntegreTest`).
- **Cérémonies** : le journal en ligne consigne l'empreinte du procès-verbal au dépôt des produits.
- **Ancrage temporel** du journal par un jeton VinaSign Time : à livrer (reste de VS-155).
- Fréquence de revue du journal par l'auditeur interne : à fixer avant la version 1.0 (référence : VS-201).

#### 5.4.5 Conservation

À fixer avant la version 1.0 (référence : VS-205 et politique d'archivage).

### 5.5 Archivage

| Élément archivé | Support |
|---|---|
| Certificats émis | Registre `certificat_emis` |
| CRL | Archive `crl_publiee` (ajout seulement) |
| Demandes et décisions | `demande_certificat` |
| Opérations sensibles | `operation_sensible` |
| Journal des opérations | Table chaînée, ajout seulement |
| Procès-verbaux de cérémonie | `proces-verbal.txt`, `proces-verbal.p7s`, imprimé signé à la main |
| Documents et preuves de la plateforme | Stockage objet MinIO à verrou d'objet, **mode de conformité** |

- Le stockage WORM conserve chaque objet jusqu'à l'heure d'écriture plus `VINASIGN_STOCKAGE_S3_CONSERVATION`
  (défaut `P3653D`) ; personne ne peut l'effacer ni le remplacer avant, pas même l'administration de MinIO
  ([archivage-immuable](../../exploitation/archivage-immuable.md)).
- Deux sites par réplication de site ; alerte au-delà de 15 minutes de retard ; exercice de restauration trimestriel.
- Durée de conservation définitive de chaque catégorie : **à fixer avant la version 1.0 (référence : VS-205)**.
- Sauvegarde et rétention de la base du schéma `confiance` : à fixer avant la version 1.0 (référence :
  `docs/exploitation/PRA.md`, VS-201).

### 5.6 Changement de clé

#### 5.6.1 AC émettrices et racine

- Nouvelle clé générée en cérémonie (ou sous double contrôle pour une AC en ligne), certifiée par la racine.
- Une AC n'émet pas de certificat qui lui survivrait (4.3) : elle doit être remplacée au plus tard 1 095 jours avant
  sa fin de validité pour continuer d'émettre des cachets de durée pleine.
- Calendrier de changement de clé des AC et de la racine : **à fixer avant la version 1.0 (référence : VS-154)**.

#### 5.6.2 Délégués OCSP

Validité de `P90D` : renouvellement avant échéance, sous double contrôle. Procédure détaillée à fixer avant la
version 1.0 (référence : VS-180).

#### 5.6.3 TSA

Régi par la TSPS : période d'usage de la clé `P365D` (configurable) plus courte que la validité `P1095D`, le service
refusant de démarrer sinon ; renouvellement par chevauchement de deux unités (VS-162).

### 5.7 Compromission et reprise après sinistre

- Procédures détaillées : [plan de compromission](../../exploitation/plan-compromission.md) (VS-206), exercé une fois
  par an avec procès-verbal.
- Moyens disponibles dans le service :

| Situation | Moyen |
|---|---|
| Soupçon sur une clé d'abonné | Suspension d'urgence par un officier, CRL d'urgence |
| Compromission confirmée d'une clé d'abonné | Révocation `compromission-cle` à deux officiers |
| Compromission d'une AC émettrice | Révocation de l'AC par la racine en cérémonie (`compromission-ac`), CRL de la racine, retrait de l'ancre de la liste de confiance VinaSign avec motif tracé (VS-190) |
| Compromission de la racine | Retrait de la liste de confiance, nouvelle hiérarchie en cérémonie |
| Perte d'un site | Second site seul (essai semestriel) ; restauration des clés depuis la sauvegarde sous quorum |
| Perte des deux sites | Copie hebdomadaire chiffrée hors site des archives ; sauvegarde de la racine hors site |
| Intégrité du journal douteuse | Vérification de la chaîne, rang de la rupture identifié |

- Plan de reprise de la plateforme : `docs/exploitation/PRA.md`.

### 5.8 Cessation d'activité

Procédure de cessation (préavis, reprise éventuelle des archives par un tiers, destruction des clés) : **à fixer
avant la version 1.0 (référence : VS-205, VS-201)**. Les principes de la PC, 5.8, s'appliquent d'ici là.

---

## 6. Contrôles techniques de sécurité

### 6.1 Génération et installation des bi-clés

#### 6.1.1 Génération

| Clé | Lieu | Procédé |
|---|---|---|
| Racine | HSM hors ligne | Cérémonie `creation-racine` ; étiquette jamais écrasée |
| AC émettrices | Partition `ac` | Demande PKCS#10 signée en cérémonie par la racine |
| Unités TSA | Partition `tsa` | Sous double contrôle ; certificat émis par l'AC Infrastructure |
| Délégués OCSP | Partition `ocsp` | Sous double contrôle ; certificat émis par l'AC concernée |
| Cachets | Partition `cachets` (plateforme) | EC P-256 générée à la validation de l'organisation |

- Attributs imposés par les gabarits SunPKCS11 : `CKA_SENSITIVE=true`, `CKA_EXTRACTABLE=false`.
- Le service **refuse au démarrage** une clé extractible, sensible mais extractible, ou non extractible mais non
  sensible (`ClePkcs11Test`, `exigerNonExtractible`).
- La cérémonie refuse toute clé qui n'est pas une clé de jeton sensible et non extractible.

#### 6.1.2 à 6.1.4 Remise des clés

- Clé privée de cachet : jamais remise ; elle reste dans la partition `cachets` du HSM de Vina.
- Clé publique vers l'AC : PKCS#10 en mTLS (cachets), sur support de cérémonie (AC émettrices).
- Clés publiques d'AC vers les parties utilisatrices : 2.1 et 2.2, empreintes SHA-256 à `/ac/empreintes`.

#### 6.1.5 Tailles et algorithmes

| Entité | Clé | Signature |
|---|---|---|
| Racine | ECDSA P-384 | ECDSA avec SHA-384 |
| AC Signatures | ECDSA P-256 | ECDSA avec SHA-256 |
| AC Infrastructure | RSA 3072 | RSA avec SHA-256 |
| Cachet | ECDSA P-256 | — |

- La fabrique accepte SHA-256, SHA-384 et SHA-512, EC ou RSA ; l'algorithme de chaque AC est fixé par sa
  configuration. Algorithmes et profils sont configurables pour une migration future (ML-DSA).
- Pour ECDSA, l'empreinte est calculée en mémoire et seule la signature (`NONEwithECDSA`) est confiée au module.

#### 6.1.6 et 6.1.7

Courbes `secp256r1` et `secp384r1`. Usages selon 1.4.1 ; `basicConstraints` et `keyUsage` critiques.

### 6.2 Protection de la clé privée

| Exigence de la PC | Pratique |
|---|---|
| 6.2.1 Module | HSM réseau FIPS 140-3 niveau 3 ; modèle à choisir et commander au jalon T0, certificat FIPS à joindre au dossier de conformité. SoftHSM2 en développement et en CI seulement |
| 6.2.2 Multipersonne | Quorum M de N sur l'administration ; partitions séparées par usage et par site, aucune clé partagée entre usages |
| 6.2.4 Sauvegarde | Sauvegarde native chiffrée sous clé de domaine ; après chaque cérémonie ou génération de clé et au moins trimestrielle, avec essai de restauration sur HSM de recette ; chaque mouvement consigné (qui, quand, empreinte) |
| 6.2.6 Transfert | Uniquement dans le domaine de sécurité du HSM |
| 6.2.8 Activation | PIN de partition lu du coffre par le service ; PIN effacé après usage ; racine : PIN à la console en cérémonie |
| 6.2.9 Désactivation | Arrêt du processus ; mise sous scellés du module de la racine en fin de cérémonie |
| 6.2.10 Destruction | Procédure à fixer avant la version 1.0 (référence : VS-206) |

### 6.3 Autres aspects

#### 6.3.1 Archivage des clés publiques

Registre `certificat_emis` et archives (5.5).

#### 6.3.2 Validités configurées

| Profil | Variable | Valeur par défaut |
|---|---|---|
| `racine` | `VINASIGN_CONFIANCE_AC_VALIDITE_RACINE` | `P7300D` |
| `ac-emettrice` | `VINASIGN_CONFIANCE_AC_VALIDITE_EMETTRICE` | `P3650D` |
| `tsa` | `VINASIGN_CONFIANCE_AC_VALIDITE_TSA` | `P1095D` (usage de la clé `P365D`) |
| `delegue-ocsp` | `VINASIGN_CONFIANCE_AC_VALIDITE_DELEGUE_OCSP` | `P90D` |
| `cachet-organisation` | `VINASIGN_CONFIANCE_AC_VALIDITE_CACHET` | `P1095D` |

Une valeur de production supérieure au maximum de la PC, 6.3.2, est une non-conformité.

### 6.4 Données d'activation

- PIN au coffre de chaque site, montés par le chart Helm `infra/helm/confiance` ; jamais dans la configuration
  versionnée ni dans un journal.
- Cartes du quorum remises à des personnes distinctes inscrites au registre des rôles.

### 6.5 Sécurité des systèmes

- Image non privilégiée ; base et schéma propres au service, jamais ceux de la plateforme.
- Erreurs HTTP sans message, trace ni nom d'exception.
- `ArchitectureTest` : aucune dépendance du service vers la plateforme.

### 6.6 Cycle de vie des systèmes

- Portes de qualité du dépôt : couverture et mutation par classe, cliquet (`qualite/cliquet.mjs --module confiance`),
  tests d'architecture, scénarios BDD exécutés par `mvn verify`.
- Chaque certificat et chaque CRL de la hiérarchie d'essai passent **pkilint sans erreur** en CI.
- Revue indépendante des profils avant la cérémonie de production (feuille de route, § 7).

### 6.7 Sécurité du réseau

- Deux connecteurs : interne (mTLS, liste de clients) et public (routes motivées seulement).
- `PadesLtaTest` vérifie que le scellement, l'horodatage et la validation n'appellent que des points de service de
  Vina (VS-163).

### 6.8 Horodatage des systèmes

- chrony avec NTS sur au moins trois sources UTC (`infra/chrony/`).
- Les dates des certificats, CRL et réponses OCSP viennent de l'horloge du système ; la CRL suspend sa publication si
  l'horloge recule.

---

## 7. Profils

### 7.1 Certificats

| Champ | Pratique |
|---|---|
| Version | X.509 v3 |
| Numéro de série | Aléatoire, 127 bits ; unique par AC au registre (contrainte de format en base) |
| `basicConstraints` | Critique ; `cA` et `pathLenConstraint` selon le profil |
| `keyUsage` | Critique, selon le profil |
| `extendedKeyUsage` | TSA : `timeStamping` seul, critique ; délégué : `OCSPSigning` |
| SKI / AKI | Présents |
| `certificatePolicies` | OID de `VINASIGN_CONFIANCE_AC_POLITIQUE` (AC émettrices, cachets) ; `VINASIGN_CONFIANCE_TSA_POLITIQUE` (TSA) |
| AIA | `<adresse publique>/ac/<code émettrice>.cer` |
| CDP | `<adresse publique>/crl/<code émettrice>.crl` |
| `id-pkix-ocsp-nocheck` | Délégué OCSP seulement |

- Profils cachets ETSI EN 319 412-3 (QCStatements, `organizationIdentifier`) : à fixer avant la version 1.0
  (référence : VS-171).
- L'AIA ne porte aujourd'hui que `caIssuers` (`FabriqueX509`) ; l'URL du répondeur OCSP n'y est pas inscrite. Son
  ajout est à fixer avant la version 1.0 (référence : VS-180).

### 7.2 CRL

| Champ | Pratique |
|---|---|
| Version | v2 |
| `thisUpdate` / `nextUpdate` | `nextUpdate` toujours présent ; écart = `validite` de l'AC |
| `cRLNumber` | Strictement croissant à partir de 1 |
| AKI | Présent |
| Motif (`reasonCode`) | Porté, sauf `non-specifie` |
| Entrées | Certificats révoqués non expirés (RFC 5280, § 3.3) |

### 7.3 OCSP

Voir 4.9.9. Réponses `BasicOCSPResponse`, `responderID` par clé, `nextUpdate` = `thisUpdate` + `PT4H` (configurable).
Les en-têtes de cache des réponses GET (RFC 5019) restent à définir (reste de VS-180).

---

## 8. Audit de conformité

| Étape | État | Référence |
|---|---|---|
| Analyse de risques et déclaration d'applicabilité du SMSI | À faire | VS-201 |
| Audit de préparation (analyse d'écart WebTrust for CAs, ETSI EN 319 401) | À faire | VS-202 |
| Audit WebTrust ponctuel, puis sur au moins six mois | Objectif, non réalisé | VS-203 |
| Inscription à une liste de confiance d'éditeur | Hors de portée tant que VS-203 n'est pas obtenu ; aucune promesse | VS-204 |

- Auditeur : présélection au jalon T0, indépendant de Vina.
- Contrôles internes déjà automatisés : vérification du journal par un vérificateur indépendant, sondes du statut,
  essais de bascule et de restauration consignés au registre d'exploitation.
- Constats suivis jusqu'à leur clôture (VS-202). Rapport publié à l'adresse publique quand il existe.

---

## 9. Autres dispositions commerciales et juridiques

| Section | Pratique |
|---|---|
| 9.1 Tarifs | À fixer avant la version 1.0 (offre commerciale VinaSign). CRL, OCSP et certificats d'AC sont gratuits |
| 9.2 Responsabilité financière | À fixer avant la version 1.0 (VS-205) |
| 9.3 Confidentialité | Demandes, motifs, journal, procès-verbaux et PIN : accès réservé aux rôles de confiance et à l'auditeur |
| 9.4 Renseignements personnels | Aucun dans le journal ni dans le sujet d'un cachet ; [EFVP](../EFVP-VinaSign.md) ; cadre : loi québécoise sur le secteur privé (Loi 25) et LPRPDE |
| 9.5 Propriété intellectuelle | Comme la PC |
| 9.6 Déclarations et garanties | Comme la PC ; aucune garantie d'acceptation par un logiciel tiers |
| 9.7 à 9.9 Exclusions, limitation, indemnisation | À fixer avant la version 1.0 (VS-205) |
| 9.10 Durée | La version 0.1 n'est pas en vigueur |
| 9.11 Avis | Par l'adresse publique |
| 9.12 Modifications | Selon 1.5.4 |
| 9.13 Différends | À fixer avant la version 1.0 (VS-205) |
| 9.14 Droit applicable | Cadre : LCCJTI et droit du Québec ; portée fixée par l'avis VS-205 |
| 9.15 Conformité | Valeur probante appréciée par l'avis VS-205 ; terminologie commerciale validée par cet avis |
| 9.16 Dispositions diverses | Aucune stipulation |
| 9.17 Autres dispositions | Aucune stipulation |
