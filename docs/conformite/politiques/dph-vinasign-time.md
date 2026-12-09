# Déclaration des pratiques d'horodatage de VinaSign Time (TSPS)

| Métadonnée | Valeur |
|---|---|
| Code de publication | `dph-vinasign-time` |
| Version | 0.1 |
| Statut | **Projet — non en vigueur** |
| Date | 2026-12-06 |
| Politique mise en œuvre | [`ph-vinasign-time`](ph-vinasign-time.md) (TSP) |
| Identifiant (OID) de la politique | À attribuer sous le PEN IANA de Vina (jalon T0) |
| Variable de configuration | `VINASIGN_CONFIANCE_TSA_POLITIQUE` |
| Propriétaire | Comité de gestion des politiques de Vina IT Solution |
| Opérateur | Vina IT Solution |
| Story | VS-200 (jalon T3) |

**Publication.** La version en vigueur est servie en PDF à `<adresse publique>/politiques/dph-vinasign-time.pdf`
(VS-175). Toute modification, même rédactionnelle, incrémente la version et ajoute une ligne à l'historique.

## Historique des versions

| Version | Date | Statut | Modifications | Approbation |
|---|---|---|---|---|
| 0.1 | 2026-12-06 | Projet | Première rédaction (VS-200) | Non approuvée |

---

## 1. Introduction

### 1.1 Objet

Ce document décrit **comment** Vina IT Solution satisfait la politique d'horodatage
[`ph-vinasign-time`](ph-vinasign-time.md) pour VinaSign Time. Chaque section renvoie à l'exigence de la TSP qu'elle
met en œuvre (« TSP § x »). Les paramètres cités sont ceux du dépôt `vinasign` à la date de cette version. Une
valeur par défaut n'est retenue en production que si l'environnement du déploiement ne la remplace pas.

Ce document est **conçu selon ETSI EN 319 421 et ETSI EN 319 401**. Il ne revendique aucun statut réglementaire ni
aucun résultat d'audit.

### 1.2 Sources de vérité

| Sujet | Source dans le dépôt |
|---|---|
| Paramètres de l'horodatage | `confiance/src/main/resources/application.yml`, bloc `vinasign.confiance.horodatage` |
| Profil du certificat de TSU | Même fichier, bloc `vinasign.confiance.autorite.profils.tsa` |
| Contexte applicatif | `confiance/src/main/java/ca/vinaitsolution/vinasign/servicesconfiance/horodatage/` |
| Scénarios exécutables | `confiance/src/bdd/resources/fonctionnalites/horodatage/` (VS-160, VS-161, VS-162) |
| Service de temps | `infra/chrony/chrony.conf` |
| HSM | [`docs/exploitation/hsm-production.md`](../../exploitation/hsm-production.md) (VS-153) |
| Déploiement à deux sites | `infra/helm/confiance/` (`values-site-a.yaml`, `values-site-b.yaml`) |
| Objectifs de service | `perf/SLI-SLO-SLA.md`, `perf/horodatage.sh` (VS-164) |
| Décision d'architecture | [VS-ADR-010](../../adr/VS-ADR-010-services-de-confiance-operes-par-vina.md) |

### 1.3 Documents liés

- CP et CPS de l'ICP Vina : [`pc-icp-vina`](pc-icp-vina.md), [`dpc-icp-vina`](dpc-icp-vina.md). La gestion des
  certificats des TSU (émission, publication, révocation, CRL, OCSP) y est décrite ; elle n'est pas répétée ici.
- Plan de compromission : [`plan-compromission`](../../exploitation/plan-compromission.md) (VS-206).

## 2. Composants

```text
Outil de signature / plateforme VinaSign
        │  POST /tsa (application/timestamp-query), connecteur public
        ▼
Service « confiance », contexte horodatage (site A et site B, sans coordination)
  TsaControleur ─► Horodater ─► PolitiqueHorodatage (décision)
                       │             ▲ MesureHorloge
                       │        HorlogeSurveillee ◄─ chronyc (relevé toutes les 16 s)
                       ▼
                RotationDesUnites ─► unité active ─► ProtocoleRfc3161 (Bouncy Castle)
                                                         │ signature
                                                         ▼
                                              HSM, partition « tsa » (PKCS#11)
  Journal des opérations chaîné (VS-155) ◄─ alertes d'horloge, démarrage, clés, configuration
  Table releve_horloge ◄─ chaque relevé de synchronisation
```

| Composant | Rôle |
|---|---|
| `TsaControleur` | Route publique `POST /tsa` ; lecture bornée du corps |
| `Horodater` | Orchestration : lecture, décision, émission ou refus du protocole |
| `PolitiqueHorodatage` | Règles de la TSP : condensés, politique, extensions, horloge |
| `HorlogeSurveillee` | Relevé de chrony, conservation, mesure de l'écart, alerte |
| `RotationDesUnites`, `ParcUnites` | Choix de la TSU en période d'usage |
| `ProtocoleRfc3161` | Codage du jeton et des refus ; contrôle du certificat au démarrage |
| `NumerosDeSerieAleatoires` | Numéros de série des jetons |

## 3. Identification de la politique (TSP § 4.2)

- L'OID est fourni par `VINASIGN_CONFIANCE_TSA_POLITIQUE`, **sans valeur par défaut**. Un OID absent ou mal formé
  empêche le démarrage.
- La même variable alimente l'extension `certificatePolicies` du profil `tsa` des certificats de TSU.
- Le jeton porte toujours cet OID. Une politique demandée est acceptée seulement si elle lui est égale ; elle n'est
  jamais recopiée telle quelle.
- OID définitif : à fixer avant la version 1.0 (référence : jalon T0, PEN IANA de Vina).

## 4. Abonnés et accès (TSP § 3.3, § 4.3)

| Accès | Mise en œuvre |
|---|---|
| Route publique | `POST /tsa`, annotée `@RoutePublique` et inscrite à `securite/donnees/surface-publique-confiance.json` avec son motif |
| Type de contenu | Demande `application/timestamp-query`, réponse `application/timestamp-reply` ; autre type → HTTP 415 |
| Taille de la demande | Au plus 4 096 octets (`VINASIGN_CONFIANCE_TSA_TAILLE_MAXIMALE_DEMANDE`) ; au-delà → HTTP 413 |
| Plateforme VinaSign | `VINASIGN_HORODATAGE_URL` liste les deux sites ; le repli `AutoritesHorodatage` passe de l'un à l'autre (VS-163) |
| Applications clientes | Route à portée `horodatage` et quota par organisation : à venir (VS-165) |
| Quotas de la route publique | À fixer avant la version 1.0 (référence : VS-165) |

Aucune donnée personnelle n'est reçue : la demande ne contient qu'une empreinte.

## 5. Gestion du cycle de vie des clés (TSP § 7.1)

### 5.1 Génération

1. La clé est générée dans la partition `tsa` du HSM du site, par une cérémonie sous double contrôle (contexte
   `controle`, VS-156) ; l'événement est consigné au journal sous le code `cle-generee`.
2. Les gabarits PKCS#11 imposent `CKA_SENSITIVE=true` et `CKA_EXTRACTABLE=false` (`infra/hsm/partition-tsa.exemple.cfg`).
3. HSM de production : deux HSM réseau validés **FIPS 140-3 niveau 3**, un par site, même modèle et même
   micrologiciel. Commande au jalon T0 ; SoftHSM2 jusqu'à leur mise en service (VS-153).
4. Algorithme et taille de la clé de la première TSU de production : à fixer avant la version 1.0 (référence :
   VS-162, cérémonie de production). Le moteur accepte EC et RSA ; l'essai de laboratoire utilise une clé EC.

### 5.2 Protection de la clé privée

- **Signature dans le module** : l'empreinte est calculée en mémoire, seule l'opération de signature est confiée au
  HSM. La clé ne sort jamais.
- **Partition dédiée** : `tsa`, avec son crypto-officier, séparée des partitions `ac`, `ocsp` et `cachets`.
- **Accès** : module désigné par `VINASIGN_CONFIANCE_TSA_MODULE_PKCS11`, PIN par `VINASIGN_CONFIANCE_TSA_PIN`, lu du
  coffre du site (`confiance-tsa-pin`) ; il ne figure dans aucun fichier de configuration ni dans aucun journal.
- **Sauvegarde** : export natif chiffré sous clé de domaine ; restauration sous quorum M de N (par exemple 3 de 5) ;
  copie au coffre de chaque site et copie croisée ; chaque mouvement consigné (qui, quand, empreinte). Fréquence :
  après chaque génération de clé et au moins une fois par trimestre, avec essai de restauration.

### 5.3 Certificat de la TSU

| Élément | Pratique |
|---|---|
| AC émettrice | AC en ligne « Infrastructure » (VS-ADR-010). L'essai `HierarchieAcTest` émet encore depuis « Signatures » : AC de production à confirmer avant la version 1.0 (référence : VS-162, cérémonie de production) |
| Profil | `tsa` : `digitalSignature` seul ; usage étendu `timeStamping` (1.3.6.1.5.5.7.3.8) seul et **critique** ; pas d'AC |
| Validité | `P1095D` (`VINASIGN_CONFIANCE_AC_VALIDITE_TSA`) |
| Contrôle du profil | pkilint sans erreur en CI (VS-170) |
| Publication | AIA et CDP vers `<adresse publique>/ac/<code>.cer` et `/crl/<code>.crl` ; chaîne fournie par `VINASIGN_CONFIANCE_TSA_CHAINE` |
| Inclusion dans le jeton | Chaîne jointe quand la demande porte `certReq` |
| Contrôles au démarrage | Chaîne présente ; usage étendu `timeStamping` seul et critique ; entité finale à `digitalSignature` ; signature d'essai vérifiée par la clé publique du certificat. Tout échec empêche le démarrage |
| Gestion du certificat | Selon la [CPS de l'ICP](dpc-icp-vina.md) |

### 5.4 Renouvellement sans interruption

- Chaque TSU est déclarée sous `vinasign.confiance.horodatage.unites.<code>` : étiquette de la clé dans le module
  (`VINASIGN_CONFIANCE_TSA_ETIQUETTE`) et chaîne de certificats.
- **Période d'usage** : `P365D` à partir du début de validité du certificat (`VINASIGN_CONFIANCE_TSA_USAGE_CLE`). Elle
  doit finir avant la fin de validité du certificat (`P1095D`), sinon le service refuse de démarrer.
- **Procédure** :
  1. générer la clé de la nouvelle TSU et faire émettre son certificat (§ 5.1, § 5.3) ;
  2. déclarer la nouvelle unité dans la configuration **avant la fin d'usage** de l'ancienne ;
  3. pendant le chevauchement, la TSU la plus récente signe dès le début de validité de son certificat ;
  4. l'ancienne cesse de signer à la fin de sa période d'usage ; ses jetons restent vérifiables jusqu'à la fin de
     validité de son certificat.
- **Preuve** : scénario `horodatage/03-renouvellement-de-cle.feature`. Les jetons émis avant, pendant et après le
  chevauchement sont vérifiés par OpenSSL.
- La configuration modifiée est consignée au journal (`configuration-modifiee`).

### 5.5 Fin de vie de la clé

- Hors de toute période d'usage, aucune TSU n'est active : la TSA répond `systemFailure` et ne signe pas.
- La déclaration de l'unité échue est retirée de la configuration après la fin de sa période d'usage.
- Destruction de la clé dans le HSM, et de ses sauvegardes : procédure à fixer avant la version 1.0 (référence :
  VS-153, VS-206).

### 5.6 Matériel cryptographique

- Réception sous double contrôle, scellés et numéros de série consignés ; seul le micrologiciel validé FIPS est
  installé.
- Initialisation sous quorum M de N : cartes remises à des personnes distinctes inscrites au registre des rôles
  (`habilitation_operateur`).
- Recette : suite `mvn verify` du service contre la partition de recette, puis horodatage vérifié par
  `openssl ts -verify`.
- Certificat FIPS 140-3 du modèle retenu : joint au dossier `docs/conformite` à la livraison (VS-153).

## 6. Horodatage (TSP § 7.2)

### 6.1 Traitement d'une demande

1. Le corps est lu, borné à 4 096 octets.
2. La demande est décodée ; un corps illisible rend `badDataFormat`.
3. `PolitiqueHorodatage` décide, dans cet ordre :

| Contrôle | Refus |
|---|---|
| Condensé parmi SHA-256, SHA-384, SHA-512 (`VINASIGN_CONFIANCE_TSA_ALGORITHMES`) ; SHA-1 refusé par le domaine quelle que soit la configuration | `badAlg` |
| Longueur de l'empreinte égale à celle du condensé | `badDataFormat` |
| Politique demandée absente ou égale à l'OID de la TSA | `unacceptedPolicy` |
| Aucune extension dans la demande | `unacceptedExtension` |
| Écart à UTC connu et dans la tolérance | `timeNotAvailable` |

4. Le jeton est produit par la TSU en période d'usage ; si aucune ne l'est, ou si le module ne signe plus, la réponse
   est `systemFailure`.
5. La réponse est toujours une réponse du protocole RFC 3161 (HTTP 200), jamais une erreur HTTP sans corps, hormis
   les refus de transport (413, 415).

### 6.2 Contenu du jeton

| Champ | Valeur |
|---|---|
| `policy` | OID de la TSP |
| `messageImprint` | Empreinte reçue, avec son algorithme |
| `serialNumber` | 127 bits aléatoires (générateur cryptographique), bit de poids fort fixé ; uniques entre instances et sites sans coordination |
| `genTime` | Heure UTC de la décision, résolution à la milliseconde |
| `accuracy` | 1 s (`VINASIGN_CONFIANCE_TSA_EXACTITUDE`) |
| `ordering` | Absent (faux) |
| `nonce` | Celui de la demande, s'il y en a un |
| Identification du signataire | ESSCertIDv2, condensé SHA-256 du certificat de la TSU |
| Certificats | Chaîne de la TSU si la demande porte `certReq` |

Preuves :

- `TsaIntegreTest` : jeton vérifié par `openssl ts -verify` avec la seule AC d'essai ;
- `horodatage/01-vinasign-time.feature` : un scénario par code de refus ;
- `DeuxSitesTsaIntegreTest` (VS-164) : deux instances, 960 jetons concurrents, aucun numéro de série en double.

### 6.3 Synchronisation avec UTC

**Service de temps** : `chronyd` sur l'hôte de chaque site (`infra/chrony/chrony.conf`), lu par le service en
lecture seule par son socket (`chrony.socketHote` du chart).

| Paramètre chrony | Valeur | Effet |
|---|---|---|
| Sources | Trois serveurs NTS (RFC 8915) d'opérateurs indépendants | Seules les sources NTS comptent pour l'exigence |
| UTC(NRC), référence nationale du Canada | Deux serveurs, sans NTS à ce jour | Source de contrôle ; comptée seulement si le CNRC sert NTS |
| `minsources` | 3 | Aucune mise à jour de l'horloge avec moins de trois sources |
| `maxdistance` | 0,1 s | Une source dont la borne d'erreur dépasse 100 ms n'est pas sélectionnable |
| `makestep` | 1,0 s, trois premières mises à jour | Saut permis au démarrage seulement ; ensuite, ajustement progressif |
| `leapsectz` | `right/UTC` | Secondes intercalaires prises de la base des fuseaux |
| `log` | `tracking measurements statistics` | Mesures conservées par chrony sous `/var/log/chrony` |

Prise en compte de NTS par le CNRC : à fixer avant la version 1.0 (référence : jalon T0).

**Surveillance par le service** :

| Paramètre | Valeur | Variable |
|---|---|---|
| Commande | `chronyc -c -n tracking`, `sources`, `authdata` | `VINASIGN_CONFIANCE_TSA_CHRONYC` |
| Délai de la commande | 5 s | `VINASIGN_CONFIANCE_TSA_DELAI_CHRONYC` |
| Intervalle de relevé | 16 s | `VINASIGN_CONFIANCE_TSA_RELEVE` |
| Fraîcheur maximale du relevé | 1 min | `VINASIGN_CONFIANCE_TSA_FRAICHEUR` |
| Sources NTS retenues exigées | 3 au moins (le domaine refuse moins) | `VINASIGN_CONFIANCE_TSA_SOURCES_MINIMALES` |
| Tolérance | 100 ms | `VINASIGN_CONFIANCE_TSA_TOLERANCE` |
| Exactitude déclarée | 1 s | `VINASIGN_CONFIANCE_TSA_EXACTITUDE` |
| Horloge non surveillée tolérée | `false` ; `true` en laboratoire seulement | `VINASIGN_CONFIANCE_TSA_HORLOGE_NON_SURVEILLEE_TOLEREE` |

Règles appliquées :

- **Écart retenu** : la borne d'erreur à UTC donnée par chrony, |décalage| + dispersion + délai / 2.
- **Écart inconnu** si chrony n'est pas synchronisé, si moins de trois sources NTS sont retenues, ou si le dernier
  relevé a plus d'une minute (chronyc muet). Sans `chronyc` configuré, l'horloge n'est pas surveillée.
- **La tolérance ne peut dépasser l'exactitude** : une configuration contraire empêche le démarrage.
- **Refus** : écart inconnu ou supérieur à 100 ms → `timeNotAvailable`.
- **Alerte** : au passage hors tolérance, une seule fois par épisode, consignée au journal des opérations
  (`horloge-hors-tolerance`, écart ou « inconnu ») et journalisée en erreur pour la supervision.
- **Conservation** : chaque relevé est inscrit dans `confiance.releve_horloge` (instant, synchronisation, décalage,
  dispersion et délai à la référence, nombre de sources NTS retenues), en ajout seulement.

Preuves : `horodatage/02-temps-trace-a-utc.feature` (trois sources : émission et relevé conservé ; deux sources :
refus et alerte « inconnu » ; borne de 150 ms : refus et alerte ; chronyc muet plus d'une minute : refus) et
`01-vinasign-time.feature` (80 ms : émission ; 150 ms : refus ; écart non mesuré hors laboratoire : refus).

Une source GNSS par site est envisagée plus tard pour l'autonomie (VS-ADR-010) ; elle ne fait pas partie de cette
version.

## 7. Gestion et exploitation (TSP § 7.3)

### 7.1 Organisation et rôles

| Rôle | Attributions |
|---|---|
| Officier de sécurité | Cérémonies de clés, approbation des opérations sensibles, porteur de carte du quorum |
| Opérateur | Exploitation courante, configuration, supervision |
| Auditeur interne | Lecture du journal et des relevés, export vérifiable |

- Opérations sensibles : proposées puis approuvées par une seconde personne distincte, habilitée et non expirée
  (`/interne/v1/controle/operations`, VS-156). Nature, rôle requis, nombre de personnes et délai viennent du
  référentiel `nature_operation_sensible`.
- Authentification multifacteur des titulaires des rôles (VS-156).
- Titulaires nommés au jalon T0. La liste nominative est tenue hors du dépôt ; seuls les rôles y figurent.

### 7.2 Personnel

- Inscription au registre des habilitations (`habilitation_operateur`) avant tout accès.
- Vérifications préalables, formation initiale et sanctions : à fixer avant la version 1.0 (référence : VS-201,
  jalon T0).

### 7.3 Gestion des actifs

Inventaire des HSM, partitions, unités, certificats, hôtes et sauvegardes : tenu dans le SMSI (référence : VS-201).
Les numéros de série des HSM et l'intégrité des scellés sont consignés dès la réception (VS-153).

### 7.4 Sécurité physique

- Un HSM réseau par site, un HSM hors ligne de la racine en coffre (hors périmètre de la TSA, voir la CPS).
- Copies de sauvegarde au coffre de chaque site.
- Exigences des locaux (zones, contrôle d'accès, protection environnementale) : à fixer avant la version 1.0
  (référence : VS-153, jalon T2).

### 7.5 Sécurité de l'exploitation et du réseau

- Service `confiance` distinct de la plateforme : schéma de base, réseau et déployable propres ; image non
  privilégiée ; aucune dépendance de code vers la plateforme (vérifiée par ArchUnit).
- **Deux connecteurs** : public, limité aux routes `@RoutePublique` (toute autre → 404) ; interne, en mTLS, réservé
  aux clients listés (client non listé → 403, sans certificat → échec TLS) (VS-151).
- Concordance des routes publiques avec `surface-publique-confiance.json` vérifiée par `SurfacePubliqueTest`.
- Déploiement par le chart `infra/helm/confiance`, une fois par site : 2 répliques au moins, mise à l'échelle de 2 à
  6, budget d'interruption, répartition par zone, sonde `/sante`.
- Secrets (PIN, clés de base) lus du coffre du site ; aucun secret ni hôte réel dans le dépôt.

### 7.6 Contrôle d'accès

- Refus par défaut : seules `POST /tsa` et les routes de publication sont publiques.
- Accès à la clé : par le seul service, avec le PIN de la partition `tsa`.
- Administration du HSM, sauvegarde et restauration : quorum M de N ; une personne seule ne peut ni sauvegarder ni
  restaurer.

### 7.7 Journalisation (TSP § 7.4)

**Journal des opérations de confiance** (contexte `journal`, VS-155) :

- entrées chaînées et scellées ; une entrée modifiée, retirée ou rescellée hors chaîne est détectée à son rang ;
- base protégée par un déclencheur qui refuse `UPDATE`, `DELETE` et `TRUNCATE` ;
- aucune donnée personnelle ni texte libre dans les détails ;
- export `GET /interne/v1/journal`, vérifiable par un outil indépendant ; `/verification` ;
- codes d'opération au référentiel `type_operation_confiance`.

| Événement | Code d'opération |
|---|---|
| Démarrage du service | `service-demarre` |
| Changement de configuration | `configuration-modifiee` |
| Génération de clé | `cle-generee` |
| Émission d'un certificat | `certificat-emis` |
| Changement de statut, révocation | `statut-certificat-change`, `revocation-confirmee` |
| Horloge hors tolérance | `horloge-hors-tolerance` |
| Opérations sensibles | `operation-sensible-proposee`, `-approuvee`, `-rejetee` |

**Autres preuves** : table `releve_horloge` (§ 6.3) ; journaux de chrony ; registre d'exploitation des essais de
bascule ; procès-verbaux des cérémonies.

| Sujet | État |
|---|---|
| Jetons émis | Non consignés individuellement ; aucune copie conservée par le service. Registre et durée : à fixer avant la version 1.0 (référence : VS-202, VS-205) |
| Durée de conservation du journal, des relevés et des journaux chrony | À fixer avant la version 1.0 (référence : VS-205, VS-202) |
| Ancrage du journal par un jeton de VinaSign Time | À réaliser (référence : VS-155) |
| Rôle applicatif sans `UPDATE` ni `DELETE` au provisionnement | À réaliser (référence : VS-155, jalon T1) |

### 7.8 Continuité et performance (TSP § 7.5, § 8)

- **Deux sites** (A et B), chacun avec sa base, son HSM et son horloge ; même configuration. Aucune coordination entre
  eux pour émettre (numéros de série aléatoires).
- **Bascule** : retrait du site défaillant du DNS public ; la plateforme passe aussi d'un site à l'autre par
  `AutoritesHorodatage`.
- **Essai de bascule semestriel**, et avant toute mise en production majeure : charge de référence, coupure du site A,
  vérification du taux d'erreur (< 0,1 % hors propagation DNS), de `/sante/statut` sur B et de l'unicité des numéros
  de série ; consignation au registre d'exploitation.
- **Porte de performance** `perf/horodatage.sh` : 50 requêtes/s pendant 2 minutes, P95 ≤ 300 ms, P99 ≤ 600 ms,
  erreurs < 0,1 %. Exécution sur la pré-production à deux sites et bascule DNS par Terraform : à réaliser (VS-164).
- **Disponibilité visée** : 99,9 % pour les deux sites, suivie par la supervision.

### 7.9 Compromission et perte de synchronisation (TSP § 7.6)

| Situation | Réponse |
|---|---|
| Écart à UTC inconnu ou hors tolérance | Automatique : refus `timeNotAvailable`, alerte consignée ; reprise d'émission dès qu'un relevé valide revient |
| Module qui ne signe plus | Automatique : refus `systemFailure` |
| Compromission, ou suspicion, de la clé d'une TSU | Retrait de l'unité de la configuration ; révocation de son certificat sous double contrôle (VS-174, selon la [CPS](dpc-icp-vina.md)) ; information des abonnés et des parties utilisatrices ; procédure du [plan de compromission](../../exploitation/plan-compromission.md) |
| Émission hors tolérance constatée après coup | Identification de la période d'après `releve_horloge` et le journal ; procédure du plan de compromission |

Le plan de compromission fait l'objet d'un exercice annuel avec procès-verbal (VS-206).

### 7.10 Cessation d'activité (TSP § 7.7)

Plan de cessation : à fixer avant la version 1.0 (référence : VS-200, jalon T3). Il précisera le préavis, la
révocation des certificats des TSU, la destruction des clés, et l'entité qui conserve le journal et les relevés.

## 8. Information des parties utilisatrices (TSP § 5.3, § 5.4)

Pour vérifier un jeton de VinaSign Time :

1. récupérer la racine Vina à `<adresse publique>/ac/<code>.cer` et comparer son empreinte à
   `<adresse publique>/ac/empreintes` ;
2. vérifier le jeton, par exemple avec `openssl ts -verify`, en donnant cette racine comme seule ancre ;
3. contrôler l'OID de politique, l'usage étendu `timeStamping` critique du certificat de la TSU et l'exactitude
   déclarée (1 s) ;
4. contrôler le statut du certificat de la TSU par la CRL indiquée dans son CDP, ou par OCSP.

Les signatures PAdES-B-LTA produites par la plateforme embarquent dans leur DSS les certificats, CRL et réponses OCSP
de chaque horodatage : elles se vérifient hors ligne avec la seule racine (VS-194). VinaSign Verify (VS-191) offre
une vérification en ligne.

Vérification par pyHanko avec la seule racine Vina, sur la TSA de service : à réaliser (référence : VS-163).

## 9. Conformité (TSP § 9)

### 9.1 Contrôles automatisés

| Exigence | Contrôle |
|---|---|
| Jeton RFC 3161 vérifiable par un outil tiers | `TsaIntegreTest` (`openssl ts -verify`) |
| Codes de refus | `horodatage/01-vinasign-time.feature` |
| Traçabilité à UTC, refus et alerte | `horodatage/02-temps-trace-a-utc.feature` |
| Renouvellement de clé sans interruption | `horodatage/03-renouvellement-de-cle.feature` |
| Unicité des numéros de série entre sites | `DeuxSitesTsaIntegreTest` |
| Profil du certificat de TSU | `HierarchieAcTest` (validation PKIX, pkilint) |
| Aucun hôte tiers sur le chemin d'horodatage de la plateforme | `PadesLtaTest` (VS-163) |
| Surface publique | `SurfacePubliqueTest` |
| Latence | `perf/horodatage.sh` |

Ces contrôles s'exécutent dans `mvn verify` du module `confiance` et dans `./ci.sh`, sous les portes de couverture et
de mutation du projet.

### 9.2 Évaluation indépendante

- Audit de préparation, analyse d'écart WebTrust for CAs et ETSI EN 319 401 : prévu (VS-202, jalon T3).
- Audit ponctuel puis sur une période : prévu (VS-203, jalon T4).
- Aucun audit n'a été réalisé à la date de cette version.

### 9.3 Révision

Cette TSPS est révisée avec la TSP et à chaque changement d'un paramètre qu'elle cite. Toute modification incrémente
la version, est approuvée par le comité de gestion des politiques et est publiée (VS-175).

## 10. Points ouverts avant la version 1.0

| Point | Référence |
|---|---|
| OID de la politique sous le PEN IANA de Vina | Jalon T0 |
| AC émettrice de production du certificat de TSU (« Infrastructure » selon VS-ADR-010, « Signatures » dans l'essai) | VS-162, cérémonie de production |
| Algorithme et taille de la clé de la première TSU de production | VS-162 |
| NTS servi par le CNRC pour UTC(NRC) | Jalon T0 |
| Procédure de destruction des clés en fin de vie | VS-153, VS-206 |
| Durée de conservation du journal, des relevés et des journaux chrony | VS-205, VS-202 |
| Registre des jetons émis et sa durée de conservation | VS-202, VS-205 |
| Quotas de la route publique et des applications | VS-165 |
| Vérifications préalables et formation du personnel | VS-201, jalon T0 |
| Exigences physiques des sites | VS-153, jalon T2 |
| Plan de cessation | VS-200, jalon T3 |
| Responsabilité, assurance, tarifs, droit applicable | VS-205, jalon T0, VS-165 (voir TSP § 5.5) |
