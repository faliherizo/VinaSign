# Politique de certification de l'ICP de Vina IT Solution

| Métadonnée | Valeur |
|---|---|
| Code de publication | `pc-icp-vina` |
| Version | 0.1 |
| Statut | **Projet — non en vigueur** |
| Date | 2026-12-06 |
| OID de la politique | À attribuer sous le PEN IANA de Vina (jalon T0) |
| Propriétaire | Comité de gestion des politiques de Vina |
| Story | VS-200 |
| Document associé | [Déclaration des pratiques de certification](dpc-icp-vina.md) (`dpc-icp-vina`) |

## Historique des versions

| Version | Date | Statut | Changement |
|---|---|---|---|
| 0.1 | 2026-12-06 | Projet — non en vigueur | Première rédaction, selon la structure RFC 3647 |

- La version en vigueur est publiée en PDF à `<adresse publique>/politiques/pc-icp-vina.pdf` (VS-175).
- Toute modification, même rédactionnelle, incrémente la version et ajoute une ligne à l'historique.
- Tant que le statut est « Projet », aucun certificat ne peut s'en réclamer.

---

## 1. Introduction

### 1.1 Présentation générale

- Ce document est la **politique de certification** (PC) de l'infrastructure à clé publique (ICP) opérée par Vina IT
  Solution (« Vina ») pour la plateforme VinaSign.
- Il dit **ce qui est exigé** des autorités de certification (AC), de l'autorité d'enregistrement (AE), des abonnés et
  des parties utilisatrices. La [déclaration des pratiques de certification](dpc-icp-vina.md) (DPC) dit **comment**
  Vina satisfait ces exigences.
- Il suit la structure de la RFC 3647. « Aucune stipulation » signifie que la présente politique n'impose rien sur le
  point.
- Les profils de certificat suivent la RFC 5280 et, pour les cachets, ETSI EN 319 412.
- Le service d'horodatage (VinaSign Time) relève d'une politique d'horodatage distincte (TSP, ETSI EN 319 421), à
  rédiger dans la même story VS-200. La présente PC ne couvre que les certificats de la TSA, pas ses jetons.
- **Positionnement.** L'ICP de Vina n'a fait l'objet d'aucun audit de conformité à ce jour. Un audit WebTrust for CAs
  est un **objectif** (VS-203), non un acquis. La racine de Vina n'est inscrite dans aucune liste de confiance tierce
  (Adobe AATL, liste eIDAS) ; aucune telle inscription n'est promise (VS-204).

### 1.2 Nom et identification du document

| Élément | Valeur |
|---|---|
| Titre | Politique de certification de l'ICP de Vina IT Solution |
| Code | `pc-icp-vina` |
| OID | À attribuer sous le PEN IANA de Vina (jalon T0). Les arcs `2.25` et `2.999` sont exclus (refusés par les linters, spike VS-150) |
| Inscription dans les certificats | Extension `certificatePolicies` des AC émettrices et des cachets d'organisation, dès l'OID attribué |

### 1.3 Participants de l'ICP

#### 1.3.1 Autorités de certification

| AC | Rôle | Exigence de fonctionnement |
|---|---|---|
| **AC racine de Vina** | Ancre de la hiérarchie ; certifie les AC émettrices ; publie sa CRL | **Hors ligne** ; clé utilisée seulement en cérémonie |
| **AC émettrice « Signatures »** | Émet les cachets d'organisation (et, plus tard, les certificats individuels, VS-173) et le délégué OCSP qui répond pour elle | En ligne, clé dans un HSM |
| **AC émettrice « Infrastructure »** | Émet les certificats de la TSA et le délégué OCSP qui répond pour elle | En ligne, clé dans un HSM |

- La racine ne certifie que des AC émettrices ; les AC émettrices ne certifient aucune autre AC (longueur de chemin 1
  pour la racine, 0 pour les AC émettrices).
- Aucune AC tierce n'est certifiée par la racine de Vina (aucune certification croisée).

#### 1.3.2 Autorités d'enregistrement

- Une seule AE, opérée par Vina (VS-172). Elle reçoit les demandes de certificat déposées par la plateforme VinaSign,
  les fait **approuver ou refuser par un opérateur d'enregistrement distinct du demandeur**, puis fait émettre le
  certificat par l'AC « Signatures ».
- Aucune AE déléguée à un tiers.

#### 1.3.3 Abonnés

| Abonné | Certificat | État |
|---|---|---|
| Organisation cliente de VinaSign, après vérification | Cachet d'organisation (personne morale) | Exigé par la présente version |
| Personne physique dont l'identité a été vérifiée | Certificat individuel de signature | Hors de la version 0.1 ; à définir avec VS-173 |
| Vina elle-même, pour ses services | Certificat de TSA, délégués OCSP | Exigé par la présente version |

#### 1.3.4 Parties utilisatrices

- Toute personne ou tout logiciel qui vérifie une signature, un cachet, un jeton d'horodatage ou une réponse OCSP
  chaînés à la racine de Vina : destinataires de documents signés, organisations clientes, VinaSign Verify.
- Une partie utilisatrice doit avoir obtenu la racine de Vina par un canal qu'elle estime fiable et en vérifier
  l'empreinte publiée (voir 2.2).

#### 1.3.5 Autres participants

| Participant | Rôle |
|---|---|
| Comité de gestion des politiques | Approuve la PC, la DPC et leurs modifications (1.5) |
| Plateforme VinaSign | Dépose les demandes d'abonnés auprès de l'AE, en mTLS ; détient les clés de cachet pour le compte des organisations (6.1.2) |
| Auditeur externe | Prévu (VS-202, VS-203) ; non encore mandaté |

### 1.4 Usage des certificats

#### 1.4.1 Usages permis

| Certificat | Usages permis | Usages de clé |
|---|---|---|
| AC racine | Signer les certificats des AC émettrices et la CRL de la racine | `keyCertSign`, `cRLSign` |
| AC émettrice | Signer les certificats d'entité finale de son périmètre et sa CRL | `keyCertSign`, `cRLSign` |
| Cachet d'organisation | Sceller au nom de l'organisation un document ou une empreinte traité par VinaSign ; engagement sur le contenu | `digitalSignature`, `nonRepudiation` (contentCommitment) |
| TSA | Signer des jetons d'horodatage RFC 3161 | `digitalSignature` ; EKU `timeStamping` seul, critique |
| Délégué OCSP | Signer les réponses OCSP pour l'AC qui l'a émis | `digitalSignature` ; EKU `OCSPSigning` ; `id-pkix-ocsp-nocheck` |

#### 1.4.2 Usages interdits

- Tout usage non listé en 1.4.1, en particulier : authentification TLS de serveur ou de client, chiffrement, signature
  de code, signature de courriel S/MIME.
- L'usage d'un certificat expiré, révoqué ou suspendu pour produire une signature.
- L'usage d'un cachet d'organisation pour représenter une personne physique.
- Tout usage présentant la signature comme dotée d'un statut juridique particulier (régime eIDAS ou autre) : aucun
  statut de ce type n'a été obtenu.
- Tout usage contraire au droit applicable (9.14, 9.15).

### 1.5 Gestion de la politique

| Section | Exigence |
|---|---|
| 1.5.1 Organisme responsable | Vina IT Solution, par son comité de gestion des politiques |
| 1.5.2 Personne à contacter | Le comité, par l'adresse de contact publiée avec la politique ; adresse et canal à fixer avant la version 1.0 (jalon T1, nom de publication réservé à T0) |
| 1.5.3 Conformité de la DPC | Le comité vérifie que la DPC met en œuvre chaque exigence de la PC avant toute publication |
| 1.5.4 Approbation | Toute version est approuvée par le comité puis publiée (2.2) et incrémente la version ; une modification qui change la sécurité ou l'usage d'un certificat exige un nouvel OID de politique |

### 1.6 Définitions et acronymes

| Terme | Définition |
|---|---|
| AC | Autorité de certification |
| AE | Autorité d'enregistrement |
| AIA | Extension *Authority Information Access* (RFC 5280) |
| CDP | Point de distribution de CRL (*CRL Distribution Points*) |
| Cachet | Certificat d'une personne morale servant à sceller des documents (ETSI EN 319 412-3) |
| Cérémonie | Opération sur la clé de la racine, scriptée, à témoins, sous procès-verbal signé |
| CRL | Liste de certificats révoqués (RFC 5280) |
| DPC | Déclaration des pratiques de certification |
| HSM | Module matériel de sécurité |
| OCSP | Protocole de statut de certificat en ligne (RFC 6960) |
| PEN | Numéro d'entreprise privé attribué par l'IANA |
| PC | Politique de certification |
| Quorum M de N | Opération qui exige M personnes parmi N porteurs habilités |
| TSA | Autorité d'horodatage (RFC 3161) |

---

## 2. Publication et diffusion

### 2.1 Dépôts

- Vina publie elle-même, à son adresse publique, sans dépôt tiers :

| Objet | Adresse |
|---|---|
| Certificat de chaque AC | `<adresse publique>/ac/<code>.cer` (DER) |
| Empreintes SHA-256 des ancres | `<adresse publique>/ac/empreintes` |
| CRL de chaque AC | `<adresse publique>/crl/<code>.crl` |
| Répondeur OCSP | `<adresse publique>/ocsp` |
| PC, DPC et autres politiques | `<adresse publique>/politiques/<code>.pdf` |

- L'adresse publique est un nom de domaine complet en `http://`, jamais une adresse IP. Elle sera inscrite
  dans des certificats valides vingt ans : **à réserver au jalon T0** et immuable ensuite.

### 2.2 Publication des informations de certification

- Les certificats des AC, leurs empreintes, leurs CRL, la PC et la DPC en vigueur sont publiés.
- Les certificats d'abonnés ne sont pas publiés.
- Chaque certificat émis porte AIA (certificat de l'émettrice) et CDP (CRL de l'émettrice) vers les adresses
  ci-dessus.

### 2.3 Moment et fréquence de publication

| Objet | Fréquence exigée |
|---|---|
| Certificat d'AC | Dès son émission en cérémonie |
| CRL d'une AC émettrice | Périodique, sans aucune interruption de validité entre deux CRL ; et sans délai après toute révocation ou suspension (4.9.7) |
| CRL de la racine | Semestrielle, et après toute révocation d'AC émettrice |
| Statut OCSP | Effet immédiat de tout changement de statut |
| PC et DPC | À chaque nouvelle version approuvée |

### 2.4 Contrôle d'accès aux dépôts

- Lecture publique, sans authentification, des seules routes listées en 2.1.
- Écriture réservée au service de confiance ; aucune écriture publique.

---

## 3. Identification et authentification

### 3.1 Nommage

| Section | Exigence |
|---|---|
| 3.1.1 Types de noms | Nom distinctif X.500 (RFC 5280) non vide dans le champ `subject` |
| 3.1.2 Noms explicites | Une AC est nommée par sa fonction et par Vina IT Solution ; un cachet porte le nom de l'organisation vérifié à l'inscription (CN et O) et son identifiant VinaSign (`serialNumber`) |
| 3.1.3 Anonymat et pseudonymes | Interdits |
| 3.1.4 Interprétation des noms | Encodage RFC 4514 ; un caractère spécial du nom d'une organisation ne peut pas ajouter d'attribut au sujet |
| 3.1.5 Unicité des noms | Garantie par l'identifiant VinaSign : deux organisations de même nom restent distinguées |
| 3.1.6 Marques de commerce | L'abonné garantit son droit d'usage du nom ; Vina n'arbitre pas les litiges et peut refuser ou révoquer sur décision exécutoire |

### 3.2 Validation initiale de l'identité

#### 3.2.1 Preuve de possession de la clé privée

La demande PKCS#10 doit être signée par la clé privée correspondante. Une AC subordonnée fournit aussi une demande
signée par sa propre clé.

#### 3.2.2 Authentification de l'identité d'une organisation

L'AE n'approuve une demande de cachet que si l'organisation a été vérifiée. Exigences minimales :

1. contrôle du domaine internet déclaré par l'organisation ;
2. validation de l'inscription par un administrateur de la plateforme ;
3. approbation de la demande par un opérateur d'enregistrement distinct de celui qui l'a déposée.

Les pièces justificatives exigées de l'organisation (immatriculation au registre des entreprises, mandat du
représentant) : **à fixer avant la version 1.0 (référence : VS-172 et avis VS-205)**.

#### 3.2.3 Authentification de l'identité d'une personne physique

Hors de la version 0.1 : aucun certificat individuel n'est émis. À définir avec VS-173.

#### 3.2.4 Informations non vérifiées

Aucune information non vérifiée n'est inscrite dans un certificat d'abonné.

#### 3.2.5 Validation de l'autorité du demandeur

La personne qui déclenche la demande au nom de l'organisation doit être administrateur de cette organisation sur
VinaSign et avoir validé l'inscription. Les exigences d'authentification forte de cette personne sont à fixer avec la
fin de VS-171 (MFA côté plateforme).

#### 3.2.6 Critères d'interopérabilité

Aucune stipulation : aucune certification croisée.

### 3.3 Identification et authentification pour un renouvellement de clé

#### 3.3.1 Renouvellement ordinaire

Le renouvellement d'un cachet suppose une organisation toujours vérifiée et active sur la plateforme ; il suit le
même chemin d'approbation par l'AE que la demande initiale.

#### 3.3.2 Renouvellement après révocation

Traité comme une demande initiale (3.2).

### 3.4 Identification et authentification d'une demande de révocation

- Une demande de révocation d'un abonné est authentifiée par la plateforme (administrateur de l'organisation).
- Une révocation à l'initiative de Vina est proposée et approuvée par deux officiers de sécurité distincts (4.9).

---

## 4. Exigences opérationnelles sur le cycle de vie des certificats

### 4.1 Demande de certificat

#### 4.1.1 Qui peut demander

- Pour un cachet : une organisation vérifiée, par la plateforme VinaSign seulement.
- Pour un certificat d'AC, de TSA ou de délégué OCSP : Vina seulement, en cérémonie ou sous double contrôle ; jamais
  par l'AE.

#### 4.1.2 Processus et responsabilités

- La demande porte un profil admissible pour l'AC visée ; un profil non déclaré admissible est refusé.
- Chaque dépôt est consigné au journal des opérations.

### 4.2 Traitement de la demande

#### 4.2.1 Identification et authentification

Selon 3.2.

#### 4.2.2 Acceptation ou refus

- Le refus porte un motif tiré d'un référentiel de motifs ; un motif hors référentiel est refusé.
- Le demandeur ne peut pas décider sa propre demande.
- Une demande décidée ne peut plus l'être une seconde fois.

#### 4.2.3 Délai de traitement

À fixer avant la version 1.0 (référence : VS-172).

### 4.3 Émission

#### 4.3.1 Actions de l'AC

- L'AC n'émet qu'après approbation par l'AE.
- Le certificat est signé dans le HSM, inscrit au registre des certificats émis puis consigné au journal **avant**
  d'être remis.
- L'AC refuse d'émettre un certificat dont la validité dépasserait la sienne ; elle ne tronque pas la validité.

#### 4.3.2 Notification

L'abonné est notifié par la plateforme ; une émission refusée l'est avec son motif.

### 4.4 Acceptation

- Le certificat est réputé accepté dès son installation par la plateforme auprès de la clé de l'organisation.
- Les certificats d'abonnés ne sont pas publiés. Aucune autre entité n'est notifiée.

### 4.5 Usage de la bi-clé et du certificat

#### 4.5.1 Par l'abonné

- Usages de 1.4.1 seulement.
- L'abonné informe Vina sans délai de tout soupçon de compromission ou d'inexactitude du certificat.

#### 4.5.2 Par la partie utilisatrice

Une partie utilisatrice :

- vérifie la chaîne jusqu'à la racine de Vina, dont elle a contrôlé l'empreinte ;
- vérifie le statut par OCSP ou CRL à l'instant pertinent ;
- respecte les usages de clé et la politique portés par le certificat.

### 4.6 Renouvellement de certificat sans changement de clé

Interdit. Tout nouveau certificat d'entité finale correspond à une nouvelle clé.

### 4.7 Renouvellement avec changement de clé

- Un cachet est renouvelé **avant son échéance**, avec une nouvelle clé générée dans le HSM.
- Le renouvellement suit 4.1 à 4.4.
- L'abonné est alerté à l'approche de l'échéance si le renouvellement n'a pas abouti.

### 4.8 Modification de certificat

Interdite. Un changement d'information (nom de l'organisation par exemple) exige un nouveau certificat et la
révocation de l'ancien pour le motif « remplacé » ou « changement d'affiliation ».

### 4.9 Révocation et suspension

#### 4.9.1 Motifs de révocation

Un certificat est révoqué dans les cas suivants (motifs de la RFC 5280, § 5.3.1) :

| Motif | Exemple |
|---|---|
| Compromission de la clé | Soupçon ou preuve d'accès non autorisé à la clé |
| Compromission de l'AC | Compromission de la clé de l'AC émettrice |
| Changement d'affiliation | L'organisation n'est plus cliente ou a changé d'identité |
| Remplacé | Nouveau certificat émis |
| Cessation d'activité | L'organisation cesse ses activités |
| Privilège retiré | L'organisation n'est plus admissible |
| Non spécifié | Aucun motif particulier déclaré |

Vina révoque aussi d'office un certificat émis par erreur, non conforme à la présente politique, ou utilisé hors de
1.4.

#### 4.9.2 Qui peut demander une révocation

- L'organisation abonnée, par la plateforme.
- Vina, par ses officiers de sécurité.

#### 4.9.3 Procédure

- Une révocation exige **deux officiers de sécurité distincts** (proposition puis approbation).
- La révocation est définitive.

#### 4.9.4 Délai de grâce

Aucun.

#### 4.9.5 Délai de traitement par l'AC

- L'effet en OCSP est immédiat dès l'approbation.
- Le délai maximal entre la réception d'une demande d'abonné et la décision : **à fixer avant la version 1.0
  (référence : VS-174)**.

#### 4.9.6 Obligation de vérification par la partie utilisatrice

La partie utilisatrice vérifie le statut (4.5.2).

#### 4.9.7 Fréquence d'émission des CRL

- AC émettrice : périodique ; la validité de chaque CRL dépasse sa période d'émission, si bien qu'il n'y a jamais
  d'intervalle sans CRL valide. **Période et validité exactes : à fixer avant la version 1.0 (référence : VS-181,
  configuration de production).**
- En plus, une CRL est publiée sans délai après chaque révocation, suspension ou levée.
- Racine : semestrielle, et après toute révocation d'AC émettrice.

#### 4.9.8 Latence maximale des CRL

Une CRL est publiée dès sa signature. Une CRL d'urgence qui échoue est reportée à la publication périodique suivante
et l'échec est consigné.

#### 4.9.9 à 4.9.16 Statut en ligne et suspension

| Section | Exigence |
|---|---|
| 4.9.9 Vérification en ligne | Répondeur OCSP (RFC 6960) pour chaque AC en ligne ; jamais « bon » pour un certificat inconnu |
| 4.9.10 Exigences de vérification en ligne | Réponses signées par un délégué OCSP émis par l'AC concernée ; validité bornée par la DPC |
| 4.9.11 Autres formes de publication | Aucune stipulation |
| 4.9.12 Compromission de clé | Clé d'abonné : révocation pour « compromission de la clé » ; clé d'AC : 5.7 |
| 4.9.13 Motifs de suspension | Soupçon de compromission à vérifier |
| 4.9.14 Qui peut suspendre | Un officier de sécurité de Vina, seul, compte tenu de l'urgence |
| 4.9.15 Procédure de suspension | Effet dès la proposition ; levée par deux officiers de sécurité distincts |
| 4.9.16 Durée maximale | À fixer avant la version 1.0 (référence : VS-174) |

### 4.10 Services de statut

#### 4.10.1 Caractéristiques opérationnelles

OCSP et CRL servis par l'adresse publique, sur deux sites.

#### 4.10.2 Disponibilité

- Le statut est surveillé en continu par des sondes ; une alerte est levée avant l'échéance d'une CRL ou d'une
  réponse OCSP.
- Objectif de disponibilité chiffré : à fixer avant la version 1.0 (référence : `perf/SLI-SLO-SLA.md`, VS-182).

#### 4.10.3 Fonctions optionnelles

Aucune stipulation.

### 4.11 Fin d'abonnement

L'abonnement prend fin à l'expiration ou à la révocation du dernier certificat de l'organisation. La fermeture du
compte de l'organisation entraîne la révocation de son cachet.

### 4.12 Séquestre et recouvrement de clé

Interdits pour toute clé de signature : aucune clé d'AC, de TSA, de délégué OCSP ou de cachet n'est séquestrée. Les
sauvegardes chiffrées de HSM (6.2.4) ne constituent pas un séquestre.

---

## 5. Contrôles physiques, procéduraux et du personnel

### 5.1 Contrôles physiques

- HSM en ligne dans deux sites distincts, en zone à accès contrôlé et journalisé.
- HSM de la racine hors ligne, sous scellés numérotés, en coffre.
- Copies de sauvegarde dans des coffres distincts, dont un hors site pour la racine.
- Exigences détaillées sur les locaux (alimentation, incendie, eau, destruction des supports) : **à fixer avant la
  version 1.0 (référence : VS-153, VS-201)**.

### 5.2 Contrôles procéduraux

#### 5.2.1 Rôles de confiance

| Rôle | Responsabilité |
|---|---|
| Officier de sécurité | Opérations sensibles (révocation, suspension et levée), cérémonies |
| Opérateur d'enregistrement | Dépôt, approbation ou refus des demandes de certificat |
| Auditeur | Lecture et vérification du journal ; aucune opération |
| Maître de cérémonie | Conduite d'une cérémonie de la racine |
| Témoin de cérémonie | Attestation des étapes d'une cérémonie ; n'exécute aucune étape |
| Crypto-officier de partition | Administration d'une partition de HSM |

#### 5.2.2 Nombre de personnes requises par tâche

| Tâche | Exigence |
|---|---|
| Révocation, levée d'une suspension | Deux officiers de sécurité distincts |
| Suspension d'urgence | Un officier de sécurité |
| Approbation d'une demande de certificat | Un opérateur d'enregistrement distinct du demandeur |
| Cérémonie de la racine | Exécutant et témoin distincts pour chaque étape |
| Administration, sauvegarde ou restauration d'un HSM | Quorum M de N ; la valeur de M et de N est à fixer au jalon T0 |

#### 5.2.3 Identification et authentification par rôle

Chaque personne est authentifiée individuellement ; l'authentification multifacteur est exigée pour les rôles de
confiance (VS-156).

#### 5.2.4 Rôles exigeant une séparation des tâches

- Un témoin n'exécute pas l'étape qu'il atteste.
- Un auditeur n'exerce aucun autre rôle de confiance.
- Le demandeur d'un certificat ne l'approuve pas ; le proposeur d'une révocation ne l'approuve pas.

### 5.3 Contrôles du personnel

- Les titulaires des rôles de confiance sont nommés par la direction de Vina (jalon T0) et inscrits au registre des
  habilitations.
- Exigences d'antécédents, de formation, de rotation et de sanctions : **à fixer avant la version 1.0 (référence :
  VS-201, SMSI)**.
- Aucun prestataire ne tient un rôle de confiance.

### 5.4 Journalisation des événements

- Sont journalisés au moins : démarrage du service, changement de configuration, génération de clé, émission de
  certificat, dépôt et décision de demande, opération sensible (proposition, approbation, rejet), changement de
  statut, publication de CRL (et report d'une CRL d'urgence), alerte d'horloge, alerte de sonde du statut,
  cérémonies.
- Le journal est **en ajout seulement** et **chaîné** : toute modification, suppression ou insertion hors chaîne est
  détectable.
- Aucune donnée personnelle ni texte libre dans le journal ; le sujet d'un certificat n'y est pas recopié.
- Le journal doit être vérifiable par un tiers à partir de son export.
- Durée de conservation : **à fixer avant la version 1.0 (référence : VS-205 et politique d'archivage)**.

### 5.5 Archivage

- Sont archivés : certificats émis, CRL publiées, demandes et décisions, procès-verbaux de cérémonie, journal des
  opérations, versions de la PC et de la DPC.
- Les archives sont immuables pendant leur durée de conservation.
- Durée de conservation : **à fixer avant la version 1.0 (référence : VS-205)**.

### 5.6 Changement de clé d'une AC

- Une AC cesse d'émettre avant que la validité restante de son certificat soit inférieure à celle des certificats
  qu'elle émet.
- La nouvelle clé d'une AC émettrice est certifiée par la racine en cérémonie ; la nouvelle racine est générée en
  cérémonie et diffusée selon 2.
- Calendrier de renouvellement des clés d'AC : **à fixer avant la version 1.0 (référence : VS-154)**.

### 5.7 Compromission et reprise après sinistre

- Un plan de compromission et de reprise est tenu et exercé au moins une fois par an, avec procès-verbal (VS-206) :
  [plan de compromission](../../exploitation/plan-compromission.md).
- Compromission d'une AC émettrice : révocation de l'AC par la racine en cérémonie, nouvelle CRL de la racine,
  révocation de ses certificats, information des abonnés et des parties utilisatrices.
- Compromission de la racine : cessation de toute confiance en la hiérarchie, information publique, nouvelle
  hiérarchie.
- Perte d'un site : le second site assure seul les services de statut et d'émission.

### 5.8 Cessation d'activité d'une AC

- Préavis aux abonnés et aux parties utilisatrices ; durée du préavis : **à fixer avant la version 1.0 (référence :
  VS-205)**.
- Révocation des certificats en vigueur pour le motif « cessation d'activité » et dernière CRL publiée avec la plus
  longue validité possible.
- Maintien de la publication des certificats d'AC et des dernières CRL, et conservation des archives, pendant la durée
  de conservation (5.5).
- Destruction des clés privées des AC sous double contrôle, avec procès-verbal.

---

## 6. Contrôles techniques de sécurité

### 6.1 Génération et installation des bi-clés

#### 6.1.1 Génération

- Toute clé d'AC, de TSA, de délégué OCSP et de cachet est générée **dans un HSM**, sensible et non extractible.
- La clé de la racine est générée en cérémonie dans le HSM hors ligne.

#### 6.1.2 Remise de la clé privée à l'abonné

- La clé du cachet d'une organisation est générée et conservée par la plateforme VinaSign dans le HSM de Vina, pour
  le compte de l'organisation. Elle ne lui est jamais remise ni exportée ; l'organisation en déclenche l'usage par la
  plateforme.

#### 6.1.3 et 6.1.4 Remise des clés publiques

- À l'AC : demande PKCS#10 signée (preuve de possession), en mTLS.
- Aux parties utilisatrices : publication selon 2.1, avec empreinte SHA-256.

#### 6.1.5 Tailles de clé

| Entité | Algorithme minimal |
|---|---|
| AC racine | ECDSA P-384 |
| AC émettrice | ECDSA P-256 ou RSA 3072 |
| Entités finales | ECDSA P-256 ou RSA 3072 au moins |

Algorithmes de condensation : famille SHA-2 seulement (SHA-256, SHA-384, SHA-512). SHA-1 est interdit.

#### 6.1.6 et 6.1.7 Paramètres et usages

- Courbes nommées NIST seulement ; génération par le générateur du HSM.
- Usages selon 1.4.1 ; `keyUsage` et `basicConstraints` sont critiques.

### 6.2 Protection de la clé privée et contrôles des modules

| Section | Exigence |
|---|---|
| 6.2.1 Normes des modules | HSM certifiés **FIPS 140-3 niveau 3** (ou EN 419 221-5) |
| 6.2.2 Contrôle multipersonne | Administration, sauvegarde et restauration sous quorum M de N (5.2.2) |
| 6.2.3 Séquestre | Interdit (4.12) |
| 6.2.4 Sauvegarde | Chiffrée sous une clé de domaine du HSM, sous quorum ; la clé ne sort jamais en clair |
| 6.2.5 Archivage de la clé privée | Interdit |
| 6.2.6 Transfert vers ou depuis un module | Seulement entre HSM du même domaine de sécurité, sous forme chiffrée |
| 6.2.7 Stockage dans le module | Toutes les clés privées de 6.1.1 |
| 6.2.8 Activation | PIN du crypto-officier de la partition, jamais dans un fichier ni un journal ; pour la racine, saisi à la console en cérémonie seulement |
| 6.2.9 Désactivation | À l'arrêt du service ou à la fin de la cérémonie |
| 6.2.10 Destruction | Sous double contrôle, avec procès-verbal (5.8) |
| 6.2.11 Évaluation du module | Voir 6.2.1 |

### 6.3 Autres aspects de la gestion des bi-clés

#### 6.3.1 Archivage des clés publiques

Les certificats sont archivés (5.5).

#### 6.3.2 Durées de validité maximales

| Certificat | Validité maximale |
|---|---|
| AC racine | 7 300 jours (20 ans) |
| AC émettrice | 3 650 jours (10 ans) |
| TSA | 1 095 jours (3 ans) ; usage de la clé limité à une durée plus courte (DPC) |
| Délégué OCSP | 90 jours |
| Cachet d'organisation | 1 095 jours (3 ans) |

### 6.4 Données d'activation

- PIN et cartes de quorum remis individuellement ; PIN conservés au coffre de chaque site.
- Aucune donnée d'activation dans le dépôt de code, la configuration ou les journaux.

### 6.5 Sécurité des systèmes informatiques

- Le service de confiance est un déployable distinct, sur un réseau isolé ; la plateforme l'appelle en mTLS, et seuls
  les clients autorisés sont admis.
- Seules les routes publiques motivées sont exposées (2.1 et horodatage).
- Les rôles de confiance s'authentifient avec MFA.

### 6.6 Contrôles techniques du cycle de vie

- Code développé sous revue, tests automatisés, tests d'architecture et test de mutation.
- Profils de certificat et de CRL contrôlés par un linter, sans erreur admise, avant toute cérémonie.
- Aucune cryptographie développée par Vina : bibliothèques maintenues seulement.

### 6.7 Sécurité du réseau

Voir 6.5. Les flux sortants du chemin de signature, d'horodatage et de statut ne visent que des points de service de
Vina.

### 6.8 Horodatage

- Les horloges des systèmes de l'ICP sont synchronisées sur UTC.
- Les exigences propres à la TSA sont dans la TSP (VS-200).

---

## 7. Profils des certificats, des CRL et d'OCSP

### 7.1 Profil des certificats

- Certificats X.509 v3 conformes à la RFC 5280 ; cachets conformes à ETSI EN 319 412-3 (à vérifier par le linter
  ETSI avec VS-171).
- Numéro de série aléatoire non prévisible, d'au moins 64 bits d'entropie.
- Extensions exigées :

| Extension | AC racine | AC émettrice | Cachet | TSA | Délégué OCSP |
|---|---|---|---|---|---|
| `basicConstraints` (critique) | CA, chemin 1 | CA, chemin 0 | non CA | non CA | non CA |
| `keyUsage` (critique) | certSign, cRLSign | certSign, cRLSign | digitalSignature, nonRepudiation | digitalSignature | digitalSignature |
| `extendedKeyUsage` | — | — | — | timeStamping (critique) | OCSPSigning |
| `certificatePolicies` | — | OID de la présente PC | OID de la présente PC | OID de la TSP | — |
| SKI / AKI | SKI | SKI, AKI | SKI, AKI | SKI, AKI | SKI, AKI |
| AIA, CDP | — | Oui, si adresse publique | Oui | Oui | Oui |
| `id-pkix-ocsp-nocheck` | — | — | — | — | Oui |

### 7.2 Profil des CRL

- CRL v2 (RFC 5280) avec `cRLNumber` strictement croissant et AKI.
- `nextUpdate` toujours présent.
- Motif de révocation porté, sauf « non spécifié ».
- Un certificat expiré quitte la CRL.

### 7.3 Profil OCSP

- Réponses RFC 6960 signées par un délégué de l'AC émettrice, certificat du délégué joint.
- Un numéro inconnu reçoit « inconnu », jamais « bon ».
- Nonce RFC 8954 repris s'il est présent et valide.

---

## 8. Audit de conformité et autres évaluations

| Section | Exigence |
|---|---|
| 8.1 Fréquence | **Aucun audit n'a eu lieu.** Prévus : audit de préparation (VS-202), puis audit WebTrust for CAs ponctuel et sur une période d'au moins six mois (VS-203), puis annuel. Ces audits sont des objectifs |
| 8.2 Auditeur | Habilité au référentiel WebTrust for CAs ; présélection au jalon T0 |
| 8.3 Relation avec l'entité auditée | Indépendant de Vina |
| 8.4 Sujets couverts | La présente PC, la DPC et leur application effective |
| 8.5 Non-conformité | Chaque constat est suivi jusqu'à sa clôture (VS-202) |
| 8.6 Communication des résultats | Rapport publié à l'adresse publique une fois obtenu ; aucune affirmation de conformité avant |

---

## 9. Autres dispositions commerciales et juridiques

### 9.1 Tarifs

À fixer avant la version 1.0 (référence : offre commerciale VinaSign). Aucun tarif n'est perçu pour la consultation
des CRL, de l'OCSP ou des certificats d'AC.

### 9.2 Responsabilité financière

Assurance de responsabilité et ressources financières : **à fixer avant la version 1.0 (référence : VS-205)**.

### 9.3 Confidentialité des informations commerciales

- Confidentiels : demandes refusées, motifs, journaux, procès-verbaux, données d'activation.
- Non confidentiels : certificats d'AC, CRL, réponses OCSP, PC, DPC.

### 9.4 Protection des renseignements personnels

- Cadre : Loi sur la protection des renseignements personnels dans le secteur privé du Québec (modifiée par la
  Loi 25) et LPRPDE.
- Aucun renseignement personnel dans le journal des opérations ni dans un certificat de cachet.
- L'évaluation des facteurs relatifs à la vie privée de VinaSign s'applique
  ([EFVP](../EFVP-VinaSign.md)).

### 9.5 à 9.13 Dispositions contractuelles

| Section | Disposition |
|---|---|
| 9.5 Propriété intellectuelle | La présente PC appartient à Vina IT Solution ; les parties utilisatrices peuvent la reproduire sans modification |
| 9.6 Déclarations et garanties | Vina garantit l'émission conforme à la politique en vigueur ; l'abonné garantit l'exactitude des informations fournies ; aucune garantie d'acceptation par un logiciel, un éditeur ou un régime légal |
| 9.7 Exclusion de garantie | À fixer avant la version 1.0 (référence : VS-205) |
| 9.8 Limitation de responsabilité | À fixer avant la version 1.0 (référence : VS-205) |
| 9.9 Indemnisation | À fixer avant la version 1.0 (référence : VS-205) |
| 9.10 Durée et fin | Effet à la publication avec le statut « en vigueur » (pas la version 0.1) ; applicable aux certificats émis sous elle jusqu'à leur expiration |
| 9.11 Avis et communications | Par l'adresse publique et le contact de 1.5.2 |
| 9.12 Modifications | Selon 1.5.4 |
| 9.13 Règlement des différends | À fixer avant la version 1.0 (référence : VS-205) |

### 9.14 Droit applicable

Cadre retenu : droit du Québec et droit fédéral canadien applicable, notamment la Loi concernant le cadre juridique
des technologies de l'information (LCCJTI). La portée exacte est fixée par l'avis juridique VS-205.

### 9.15 Conformité au droit applicable

Les participants se conforment au droit de 9.14. La valeur probante d'une signature ou d'un cachet émis sous la
présente politique est appréciée par l'avis VS-205 ; aucun statut juridique particulier n'est revendiqué.

### 9.16 Dispositions diverses

Aucune stipulation.

### 9.17 Autres dispositions

La terminologie commerciale et juridique de l'ICP est soumise à l'avis VS-205 ; aucun statut juridique particulier
n'est revendiqué avant une décision formelle.
