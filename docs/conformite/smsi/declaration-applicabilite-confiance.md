# Déclaration d'applicabilité du SMSI — services de confiance de VinaSign

| Métadonnée | Valeur |
|---|---|
| Code | `smsi-dda-confiance` |
| Version | 0.1 |
| Statut | **Projet** |
| Date | 2026-12-06 |
| Propriétaire | Architecte sécurité et ICP, pour le comité de gestion des politiques de Vina |
| Approbation | Direction de Vina IT Solution |
| Périodicité de revue (proposée) | **Annuelle**, et après tout changement majeur (définition : [analyse de risques](analyse-de-risques-confiance.md), § 2.4) |
| Story | VS-201 (jalon T3) |
| Référentiel | Annexe A d'ISO/IEC 27001:2022 (93 mesures) ; exigences complémentaires d'ETSI EN 319 401 |
| Document associé | [Analyse de risques](analyse-de-risques-confiance.md) (scénarios R01 à R23, plan P01 à P24) |

## Historique des versions

| Version | Date | Statut | Changement |
|---|---|---|---|
| 0.1 | 2026-12-06 | Projet | Première déclaration, état au 2026-12-06 |

---

## 1. Périmètre et lecture

- **Périmètre** : celui de l'analyse de risques, § 1.2 — service `confiance/`, racine hors ligne, HSM, deux sites,
  temps, archivage immuable, publication, frontière avec `serveur/`.
- **Intitulés** : seuls les intitulés des mesures sont cités, en traduction libre ; le texte des mesures est celui de
  la norme.
- **Aucune certification** : cette déclaration prépare l'audit de préparation (VS-202). Elle n'atteste aucune
  conformité évaluée par un tiers.

| État | Définition |
|---|---|
| **En place** | Mis en œuvre et prouvé dans le dépôt par un essai automatisé, un code ou une procédure applicable au laboratoire (jalon T1). Le déploiement de production suit au jalon T2 |
| **Partiel** | Une partie existe et est prouvée ; le reste est nommé avec sa référence |
| **Prévu** | Rien d'opérant n'existe ; référence de la story, du jalon ou de l'action P du plan de traitement |

Abréviations des preuves : `confiance/…Test` désigne un essai du module `confiance` (exécuté par `mvn verify`) ;
`.feature` un scénario BDD de `confiance/src/bdd/resources/fonctionnalites/` ; « AR » l'analyse de risques.

---

## 2. Synthèse

| Thème | Mesures | Applicables | Exclues | En place | Partielles | Prévues |
|---|---:|---:|---:|---:|---:|---:|
| A.5 Mesures organisationnelles | 37 | 37 | 0 | 1 | 26 | 10 |
| A.6 Mesures liées aux personnes | 8 | 8 | 0 | 0 | 1 | 7 |
| A.7 Mesures physiques | 14 | 14 | 0 | 0 | 0 | 14 |
| A.8 Mesures technologiques | 34 | 33 | 1 | 10 | 22 | 1 |
| **Total** | **93** | **92** | **1** | **11** | **49** | **32** |

Lecture : les mesures techniques du code sont largement en place ; les mesures physiques et celles du personnel
n'existent pas encore, faute de HSM, de sites et de titulaires nommés (jalons T0 et T2).

---

## 3. A.5 — Mesures organisationnelles

### 3.1 Gouvernance, politiques et rôles

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 5.1 | Politiques de sécurité de l'information | Oui | Tous risques ; exigée par EN 319 401 | Partiel | CP, DPC, PH, DPH en version 0.1 « Projet » (`docs/conformite/politiques/`, `PolitiquesRedigeesTest`) ; politique générale du SMSI et approbation par le comité : VS-200, T3 |
| 5.2 | Fonctions et responsabilités liées à la sécurité de l'information | Oui | R13, R17 | Partiel | Rôles au référentiel `role_operateur_confiance` (DPC 5.2.1) ; cellule de crise par rôles (`docs/exploitation/plan-compromission.md` § 2) ; titulaires à nommer (T0) |
| 5.3 | Séparation des tâches | Oui | R06, R13, R16 | Partiel | Second officier distinct (`ControleDomaineTest`), approbateur ≠ demandeur (`EnregistrementDomaineTest`), témoin ≠ exécutant (`CeremonieRefusTest`), auditeur sans approbation (403) ; liste des cumuls interdits proposée (AR § 9), à approuver |
| 5.4 | Responsabilités de la direction | Oui | Tous risques | Prévu | Décisions T0 (feuille de route § 8) ; acceptation des risques (AR § 11) |
| 5.5 | Contacts avec les autorités | Oui | R01, R12 | Prévu | Liste des autorités (Commission d'accès à l'information, programmes de confiance, CNRC) à établir avec l'avis VS-205 |
| 5.6 | Contacts avec des groupes d'intérêt spécifiques | Oui | R21 | Prévu | Veille sectorielle ICP et horodatage (P23) |
| 5.7 | Renseignements sur les menaces | Oui | R15, R21 | Partiel | Bases de vulnérabilités par Trivy (`.github/workflows/ci.yml`) ; veille cryptographique semestrielle proposée (P23) |
| 5.8 | Sécurité de l'information dans la gestion de projet | Oui | R15, R20 | En place | Définition de « terminé » par story (`docs/architecture/05-Backlog-et-stories.md`) ; ADR (`docs/adr/VS-ADR-010-…`) ; suivi des restes par story (`docs/architecture/08-Suivi-des-stories.md`) |

### 3.2 Actifs et information

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 5.9 | Inventaire des informations et autres actifs associés | Oui | R01, R09 | Partiel | Catégories d'actifs (AR § 3) ; partitions (`docs/exploitation/hsm-production.md` § 1) ; inventaire nominatif au registre d'exploitation : prévu à la réception des HSM (VS-153) |
| 5.10 | Utilisation correcte de l'information et des autres actifs associés | Oui | R13 | Prévu | Charte des rôles de confiance, avec les propositions d'AR § 9 (T0) |
| 5.11 | Restitution des actifs | Oui | R13 | Prévu | Retrait des cartes du quorum et des habilitations au départ (AR § 9) |
| 5.12 | Classification des informations | Oui | R12, R13 | Partiel | Besoins D, I, C, P par actif (AR § 3.1) ; catégories confidentielles (DPC 9.3) ; schéma formel à approuver |
| 5.13 | Marquage des informations | Oui | R12 | Prévu | Marquage des procès-verbaux, sauvegardes et supports selon le schéma de 5.12 |
| 5.14 | Transfert des informations | Oui | R10, R17 | Partiel | mTLS plateforme ⇔ service (`ExpositionTest`) ; artefacts publics signés (CRL, OCSP, jetons) ; procès-verbal signé CMS (`CeremonieTest`) ; transport des sauvegardes et des cartes hors site : procédure à écrire (VS-153) |

### 3.3 Accès et identités

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 5.15 | Contrôle d'accès | Oui | R02, R10, R17 | Partiel | Refus par défaut : connecteur public limité aux `@RoutePublique` (`SurfacePubliqueTest`, `ConnecteurPublicTest`), liste de clients mTLS (`ExpositionTest`) ; accès physique et accès administrateur à la base : prévus (P03, P10) |
| 5.16 | Gestion des identités | Oui | R17 | Partiel | Registre `habilitation_operateur` ; identités transmises par la plateforme (constat C4) ; authentification propre au service : P12 |
| 5.17 | Informations d'authentification | Oui | R19 | Partiel | PIN au coffre, jamais en fichier ni en journal, effacé après usage (`ClePkcs11Test`) ; PIN de la racine à la console (`infra/ceremonie/README.md`) ; coffre infonuagique à remplacer (constat C1, P15) |
| 5.18 | Droits d'accès | Oui | R13 | Partiel | Habilitation et expiration vérifiées à l'approbation (`ControleDomaineTest`) ; revue semestrielle des habilitations proposée (AR § 9) |

### 3.4 Fournisseurs et services en nuage

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 5.19 | Sécurité de l'information dans les relations avec les fournisseurs | Oui | R09, R14, R19 | Prévu | Fournisseurs HSM, sources NTS, hébergement des sites : exigences à fixer à la commande (T0) |
| 5.20 | La sécurité de l'information dans les accords conclus avec les fournisseurs | Oui | R09 | Prévu | Contrat de maintenance HSM avec destruction sur place (AR § 9) |
| 5.21 | Gestion de la sécurité de l'information dans la chaîne d'approvisionnement TIC | Oui | R15 | Partiel | SBOM CycloneDX, Trivy bloquant, gitleaks (`.github/workflows/`) ; aucune cryptographie maison (VS-ADR-010) ; signature d'images et épinglage par empreinte : P14 |
| 5.22 | Surveillance, revue et gestion des changements des services fournisseurs | Oui | R14 | Partiel | Sources de temps surveillées à chaque relevé (`HorlogeSurveillee`, `ChronyTest`) ; revue annuelle des fournisseurs : prévue |
| 5.23 | Sécurité de l'information dans l'utilisation de services en nuage | Oui | R19 | Partiel | Aucun tiers sur le chemin de signature (`PadesLtaTest`, VS-163) ; coffre `azure` des PIN encore présent (constat C1) |

### 3.5 Incidents et continuité

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 5.24 | Planification et préparation de la gestion des incidents liés à la sécurité de l'information | Oui | R01 à R04, R22 | Partiel | Plan de compromission (VS-206) ; premier exercice : P19 |
| 5.25 | Évaluation des événements liés à la sécurité de l'information et prise de décision | Oui | R05, R07, R10 | Partiel | Déclencheurs (plan § 1) ; alertes `StatutSondeEnAlerte` (`infra/supervision/alertes-confiance.yml`), `horloge-hors-tolerance` ; grille de tri des événements à formaliser |
| 5.26 | Réponse aux incidents liés à la sécurité de l'information | Oui | R01 à R04, R22 | Partiel | Suspension d'urgence, révocation à deux officiers, CRL d'urgence (`controle/01-double-controle-et-revocation.feature`, `RevoquerCertificatTest`) ; CRL de la racine portant les AC révoquées (`CeremonieRefusTest`) ; procédures non exercées |
| 5.27 | Tirer des enseignements des incidents liés à la sécurité de l'information | Oui | Tous | Prévu | Procès-verbal d'exercice et constats suivis (plan § 5, VS-202) |
| 5.28 | Recueil de preuves | Oui | R07, R13 | Partiel | Journal chaîné vérifiable (`JournalIntegreTest`), procès-verbaux signés, relevés de synchronisation conservés (`HorlogeIntegreTest`) ; préservation de la base en incident : procédure (plan § 4) |
| 5.29 | Sécurité de l'information durant une perturbation | Oui | R05, R08, R14 | Partiel | Refus sûr hors tolérance (`PolitiqueHorodatageTest`), CRL suspendue si l'horloge recule (`CrlDomaineTest`), « inconnu » jamais « bon » (`ProtocoleRfc6960Test`) ; plan de continuité propre au périmètre : prévu (constat C7) |
| 5.30 | Préparation des TIC pour la continuité d'activité | Oui | R08, R09, R18 | Partiel | Deux sites (`DeuxSitesTsaIntegreTest`, `infra/helm/confiance/values-site-*.yaml`), essai de bascule (hsm-production § 5), restauration d'archive (archivage-immuable § 4) ; aucun essai réalisé (P17, P18) |

### 3.6 Conformité et exploitation

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 5.31 | Exigences légales, statutaires, réglementaires et contractuelles | Oui | R12, R06 | Partiel | Cadre cité (LCCJTI, Loi 25, LPRPDE : DPC 9.4, 9.14) ; avis juridique VS-205 à faire |
| 5.32 | Droits de propriété intellectuelle | Oui | R15 | Partiel | Composants et licences recensés par la SBOM CycloneDX ; politique de licences : prévue |
| 5.33 | Protection des enregistrements | Oui | R07, R18 | Partiel | Journal et archive des CRL en ajout seul (`JournalIntegreTest`, `CrlIntegreTest`) ; WORM en mode de conformité (`StockageS3VerrouilleTest`) ; durées de conservation : VS-205 |
| 5.34 | Vie privée et protection des renseignements personnels | Oui | R12 | Partiel | Journal sans renseignement personnel (`JournalDomaineTest`) ; [EFVP](../EFVP-VinaSign.md) de la plateforme ; EFVP du périmètre avant VS-173 (P21) |
| 5.35 | Révision indépendante de la sécurité de l'information | Oui | Tous | Prévu | Audit de préparation (VS-202), audit WebTrust (VS-203) |
| 5.36 | Conformité aux politiques, règles et normes de sécurité de l'information | Oui | R15, R20 | Partiel | Contrôles automatisés : `PolitiquesRedigeesTest`, `SurfacePubliqueTest`, `ArchitectureTest`, pkilint (`HierarchieAcTest`), cliquet (`qualite/cliquet.mjs --module confiance`) ; revue de conformité périodique : prévue (VS-202) |
| 5.37 | Procédures d'exploitation documentées | Oui | R08, R09, R16, R18 | Partiel | `docs/exploitation/hsm-production.md`, `archivage-immuable.md`, `plan-compromission.md`, `infra/ceremonie/README.md` ; plan de reprise propre au périmètre : prévu (constat C7) |

---

## 4. A.6 — Mesures liées aux personnes

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 6.1 | Sélection des candidats | Oui | R13 | Prévu | Proposition d'AR § 9 ; à appliquer à la nomination (T0, P16) |
| 6.2 | Termes et conditions du contrat de travail | Oui | R13 | Prévu | Clause de sécurité et de confidentialité (AR § 9, P16) |
| 6.3 | Sensibilisation, enseignement et formation en sécurité de l'information | Oui | R13, R16 | Prévu | Formation initiale et annuelle, répétition à blanc obligatoire (AR § 9) ; la répétition est déjà exigée par l'outil (`CeremonieRefusTest`) |
| 6.4 | Processus disciplinaire | Oui | R13 | Prévu | Sanctions graduées (AR § 9, P16) |
| 6.5 | Responsabilités consécutivement à la fin ou à la modification du contrat de travail | Oui | R13 | Prévu | Retrait immédiat des habilitations et des cartes (AR § 9) |
| 6.6 | Engagements de confidentialité ou de non-divulgation | Oui | R12, R13 | Prévu | Engagement signé avant habilitation (AR § 9) |
| 6.7 | Travail à distance | Oui | R13, R15 | Prévu | Proposition : cérémonies et administration des HSM sur site seulement ; opérations sensibles à distance depuis un poste géré, sous MFA (P12) |
| 6.8 | Déclaration des événements liés à la sécurité de l'information | Oui | Tous | Partiel | Obligation de signalement à l'officier de garde (plan de compromission § 1) ; canal et officier de garde à mettre en place (T0) |

---

## 5. A.7 — Mesures physiques

Aucune mesure physique n'est en place : les sites, la salle forte et le coffre ne sont pas encore définis. Les
exigences proposées sont à l'AR § 9 (« Locaux ») ; elles tranchent les points ouverts de la PC 5.1, de la DPC 5.1 et
de la PH 7.3.4.

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 7.1 | Périmètres de sécurité physique | Oui | R01, R09 | Prévu | Trois zones (AR § 9) ; VS-153, T2 |
| 7.2 | Les entrées physiques | Oui | R01, R13 | Prévu | Accès à deux personnes, badge et second facteur (AR § 9) |
| 7.3 | Sécurisation des bureaux, des salles et des installations | Oui | R01 | Prévu | Salle forte des HSM, coffre ignifuge (AR § 9) |
| 7.4 | Surveillance de la sécurité physique | Oui | R01, R13 | Prévu | Vidéosurveillance, registre d'accès (AR § 9) |
| 7.5 | Protection contre les menaces physiques et environnementales | Oui | R08, R09 | Prévu | Incendie, eau (AR § 9) ; copie hors site des archives (archivage-immuable § 4) |
| 7.6 | Travail dans les zones sécurisées | Oui | R01, R16 | Prévu | Cérémonie : témoin présent, scellés numérotés (DPC 5.1) |
| 7.7 | Bureau propre et écran vide | Oui | R12, R13 | Prévu | Règle pour la salle de cérémonie et les postes des rôles de confiance |
| 7.8 | Emplacement et protection du matériel | Oui | R09 | Prévu | HSM en baie fermée de la salle forte, un par site (hsm-production § 1) |
| 7.9 | Sécurité des actifs hors des locaux | Oui | R01, R09 | Prévu | Copie de la racine au coffre hors site, cartes du quorum (hsm-production § 4) |
| 7.10 | Supports de stockage | Oui | R09, R18 | Prévu | Sauvegardes HSM chiffrées et copie hebdomadaire chiffrée des archives (procédures écrites, non mises en œuvre) |
| 7.11 | Services généraux | Oui | R08 | Prévu | Alimentation secourue, climatisation (AR § 9) |
| 7.12 | Sécurité du câblage | Oui | R08, R17 | Prévu | Liaisons des HSM dans la salle forte |
| 7.13 | Maintenance du matériel | Oui | R09 | Prévu | Contrat de maintenance HSM (AR § 9) |
| 7.14 | Élimination ou recyclage sécurisé(e) du matériel | Oui | R01, R03 | Prévu | Destruction des clés et des supports sous double contrôle (points ouverts PH 7.1.5, DPC 6.2.10 ; VS-153, VS-206) |

---

## 6. A.8 — Mesures technologiques

### 6.1 Postes, accès et authentification

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 8.1 | Terminaux finaux des utilisateurs | Oui | R13, R15 | Partiel | Poste de cérémonie hors ligne constaté par la première étape du script (`infra/ceremonie/creation-racine.exemple.json`) ; postes des rôles de confiance : exigences à définir |
| 8.2 | Droits d'accès privilégiés | Oui | R10, R13 | Partiel | Opérations sensibles sous double contrôle (`ControleIntegreTest`) ; quorum M de N des HSM (procédure) ; accès administrateur à la base : P10 |
| 8.3 | Restriction d'accès aux informations | Oui | R10, R12, R17 | En place | Connecteur public limité aux routes motivées (`SurfacePubliqueTest`, `securite/donnees/surface-publique-confiance.json`) ; routes internes en mTLS seulement (`ExpositionTest`) ; bilan public sans cause d'échec (`SanteControleurTest`) |
| 8.4 | Accès aux codes source | Oui | R15 | Partiel | Intégration bloquante (`.github/workflows/ci.yml`) ; secrets absents du dépôt (gitleaks) ; règles d'accès au dépôt et protection de branche : à documenter |
| 8.5 | Authentification sécurisée | Oui | R17 | Partiel | mTLS à liste de clients (`ExpositionTest`, `exposition/01-connecteurs.feature`) ; MFA des rôles de confiance : reste de VS-171, P12 |

### 6.2 Exploitation

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 8.6 | Dimensionnement | Oui | R11 | Partiel | HPA 2 à 6, ressources (`infra/helm/confiance/values.yaml`) ; porte `perf/horodatage.sh` (P95 ≤ 300 ms à 50 req/s, `perf/SLI-SLO-SLA.md`) ; mesure sur la préproduction à deux sites : P17 |
| 8.7 | Protection contre les programmes malveillants | Oui | R15 | Partiel | Image minimale non privilégiée, système de fichiers en lecture seule, capacités retirées (`infra/helm/confiance/templates/service.yaml`) ; postes : à définir |
| 8.8 | Gestion des vulnérabilités techniques | Oui | R15, R11 | Partiel | Trivy bloquant HIGH/CRITICAL ; campagne d'intrusion de `securite/` limitée à la plateforme : routes publiques de `confiance` à ajouter (VS-202) |
| 8.9 | Gestion des configurations | Oui | R16, R20 | En place | Configuration validée au démarrage, refus sinon (`ConfigurationExpositionTest`, `AutoriteProprietesTest`, `CrlProprietesTest`, `PublicationProprietesTest`) ; valeurs requises du chart (`required`) ; changement consigné `configuration-modifiee` |
| 8.10 | Suppression des informations | Oui | R12, R01 | Partiel | PIN effacé après usage (`ClePkcs11Test`) ; produits de répétition détruits (`infra/ceremonie/README.md`) ; destruction des clés en fin de vie : VS-153, VS-206 |
| 8.11 | Masquage des données | Oui | R12 | En place | Détails du journal contraints, valeur interdite non recopiée (`JournalDomaineTest`) ; erreurs sans détail (`SecuriteConfianceTest`) ; journaux de la plateforme masqués (`MasqueRenseignementsTest`) |
| 8.12 | Prévention de la fuite de données | Oui | R01, R02, R12 | Partiel | Clés non extractibles exigées (`ClePkcs11Test`, gabarits `infra/hsm/`) ; gitleaks ; sorties réseau non restreintes (constat C5) |
| 8.13 | Sauvegarde des informations | Oui | R07, R09, R18 | Partiel | Sauvegarde HSM sous quorum (procédure) ; réplication MinIO et copie hors site (procédure) ; base du schéma `confiance` : proposition AR § 9 |
| 8.14 | Redondance des moyens de traitement de l'information | Oui | R08 | Partiel | Deux sites sans coordination (`DeuxSitesTsaIntegreTest`), PDB et répartition par zone ; préproduction non montée (P17) |

### 6.3 Journalisation, surveillance et temps

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 8.15 | Journalisation | Oui | R07, R13 | Partiel | Journal chaîné, ajout seul, vérifiable (`JournalDomaineTest`, `JournalIntegreTest`) ; ancrage par jeton (P09), rétention (VS-205) et revue (AR § 9) restants |
| 8.16 | Activités de surveillance | Oui | R08, R10, R05 | En place | Sondes CRL et OCSP par l'adresse publique (`SonderStatutTest`, `SondesStatutIntegreTest`, `exploitation/01-sondes-du-statut.feature`) ; règles Prometheus et tableau (`infra/supervision/`) ; alerte d'horloge consignée |
| 8.17 | Synchronisation des horloges | Oui | R05, R14 | Partiel | NTS, trois sources exigées, refus hors tolérance (`SynchronisationDomaineTest`, `horodatage/02-temps-trace-a-utc.feature`) ; trois sources seulement déclarées (constat C2, P05) |
| 8.18 | Utilisation de programmes utilitaires à privilèges | Oui | R13, R16 | Partiel | `chronyc` en lecture par socket monté (`confiance/Dockerfile`, chart) ; `CeremonieCli` sous témoin ; outils d'administration du HSM : règles à définir (VS-153) |
| 8.19 | Installation de logiciels sur des systèmes en exploitation | Oui | R15 | Partiel | Image immuable, `readOnlyRootFilesystem`, `runAsNonRoot` (`infra/helm/confiance/templates/service.yaml`) ; vérification de signature à l'admission : P14 |

### 6.4 Réseau

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 8.20 | Sécurité des réseaux | Oui | R11, R17 | Partiel | `NetworkPolicy` en entrée (`infra/helm/confiance/templates/reseau.yaml`) ; mTLS ; restriction des sorties : constat C5 |
| 8.21 | Sécurité des services réseau | Oui | R08, R11 | Partiel | `Ingress` par site ; basculement DNS (reste de VS-164) et filtrage volumétrique en amont (R11) : prévus |
| 8.22 | Cloisonnement des réseaux | Oui | R17, R01 | En place | Deux connecteurs séparés (`SeparationDesConnecteurs`, `ConnecteurPublicTest`, `ExpositionTest`) ; connecteur interne limité à l'espace de noms de la plateforme ; racine hors ligne (`HierarchieAcTest` : racine non déclarée au service) |
| 8.23 | Filtrage Web | Oui | R15 | Prévu | Filtrage des sorties des services et des postes des rôles de confiance (avec C5) |

### 6.5 Cryptographie et développement

| N° | Mesure | Appl. | Justification | État | Preuve ou référence |
|---|---|:-:|---|---|---|
| 8.24 | Utilisation de la cryptographie | Oui | R01 à R04, R20, R21 | Partiel | Bouncy Castle et PKCS#11, SHA-2 seulement, profils configurables (`ProfilCertificat`, `PolitiqueHorodatageTest`, `FabriqueX509Test`) ; pkilint et `openssl` (`HierarchieAcTest`, `TsaIntegreTest`) ; clés de production en HSM : VS-153 |
| 8.25 | Cycle de vie de développement sécurisé | Oui | R15 | En place | Couverture et mutation à 100 % sur `confiance`, cliquet (`qualite/cliquet.mjs --module confiance`), scénarios BDD exécutés par `mvn verify`, chaîne `ci.sh` |
| 8.26 | Exigences de sécurité des applications | Oui | R10, R11 | En place | Chaque route publique motivée et protégée (`surface-publique-confiance.json`, `SurfacePubliqueTest`) ; corps bornés, refus du protocole (`TsaIntegreTest`, `OcspIntegreTest`) |
| 8.27 | Principes d'ingénierie et d'architecture des systèmes sécurisés | Oui | R15, R17 | En place | Service séparé, schéma et réseau propres (VS-ADR-010) ; aucune dépendance vers la plateforme (`ArchitectureTest`) ; refus par défaut |
| 8.28 | Codage sécurisé | Oui | R10, R15 | En place | Aucune cryptographie maison ; invariants au domaine (`PolitiqueOcsp`, `PolitiqueCrl`, `PolitiqueEnregistrement`) ; test de mutation |
| 8.29 | Tests de sécurité dans le développement et l'acceptation | Oui | R10, R11, R17 | Partiel | `ExpositionTest`, `SurfacePubliqueTest`, `openssl ts -verify`, `openssl ocsp`, pkilint ; test d'intrusion des routes publiques de `confiance` : prévu (VS-202) |
| 8.30 | Développement externalisé | **Non** | — | Exclue | Aucun développement du périmètre n'est confié à un tiers (VS-ADR-010, option 3 retenue). Les bibliothèques et le micrologiciel HSM relèvent de 5.21. À réévaluer si un développement est externalisé |
| 8.31 | Séparation des environnements de développement, de test et de production | Oui | R02, R16 | Partiel | SoftHSM2 en CI, HSM en production ; horloge non mesurée refusée hors laboratoire (`PolitiqueHorodatageTest`) ; production de cérémonie refusée sans répétition (`CeremonieRefusTest`) ; préproduction à monter (T2) |
| 8.32 | Gestion des changements | Oui | R15, R16 | Partiel | Portes de la CI, ADR, changement de configuration consigné ; approbation formelle des changements de production : prévue |
| 8.33 | Informations de test | Oui | R12 | En place | Certificats et jetons d'essai générés par les essais (`CertificatsDEssai`, `JetonSoftHsm`, `CeremonieDEssai`) ; aucune donnée de production dans les essais |
| 8.34 | Protection des systèmes d'information pendant les tests d'audit | Oui | R13 | Partiel | Rôle `auditeur` en lecture seule (403 sur toute approbation) ; export du journal sans écriture ; plan des audits sur environnement de recette : VS-202 |

---

## 7. Exigences complémentaires d'ETSI EN 319 401 non couvertes par l'annexe A

Exigences propres aux prestataires de services de confiance, sans équivalent direct dans l'annexe A. Les exigences
spécifiques aux AC (EN 319 411-1) et aux TSA (EN 319 421) sont traitées par la CP, la DPC, la PH et la DPH.

| Exigence (thème EN 319 401) | État | Preuve ou référence |
|---|---|---|
| Évaluation des risques du prestataire, revue périodique (§ 5) | Partiel | [Analyse de risques](analyse-de-risques-confiance.md) v0.1 ; approbation de la direction à obtenir |
| Déclaration des pratiques publiée (§ 6.1) | Partiel | DPC et DPH v0.1 ; publication `GET /politiques/{code}.pdf` (`ConsulterPublicationsTest`) ; version 1.0 : VS-200 |
| Conditions générales aux abonnés et aux parties utilisatrices, publiées (§ 6.2) | Prévu | PH 6.3 ; VS-205 |
| Politique de sécurité approuvée par la direction et communiquée (§ 6.3) | Prévu | Politique du SMSI : VS-201 suite, T3 |
| Fiabilité de l'organisation : ressources financières, assurance de responsabilité (§ 7.1) | Prévu | Points ouverts PC 9.2, PH 5.5 ; VS-205, T0 |
| Services non discriminatoires et accessibles, y compris aux personnes handicapées (§ 7.1) | Partiel | Routes publiques sans condition ; page Verify conforme WCAG 2.2 AA par axe-core (`socle/04-verification-publique.feature`, non encore exécuté) |
| Rôles de confiance nommés par la direction, acceptés par écrit, sans conflit d'intérêts (§ 7.2) | Prévu | Nomination T0 ; cumuls interdits (AR § 9) |
| Conservation des preuves d'exploitation sur la durée requise, y compris après cessation (§ 7.10) | Partiel | Journal, archive des CRL, WORM (5.33) ; durée et entité de conservation : VS-205 |
| Plan de cessation d'activité tenu à jour (§ 7.12) | Prévu | DPC 5.8, PH ; VS-200, VS-205 |
| Notification des violations de sécurité aux personnes touchées et aux autorités, dans des délais fixés (§ 7.9) | Prévu | Plan de compromission : communication décidée par la direction ; délais à fixer avec VS-205 |
| Traitement des vulnérabilités critiques dans un délai borné, balayages et tests d'intrusion périodiques (§ 7.8) | Partiel | Trivy à chaque intégration ; tests d'intrusion du périmètre et délai de correction : VS-202 |
| Journalisation des événements de sécurité horodatés avec une exactitude connue (§ 7.10) | En place | Journal chaîné horodaté par l'horloge système synchronisée NTS (`JournalIntegreTest`, `ChronyTest`) |
| Évaluation de conformité par un organisme indépendant | Prévu | VS-202 (préparation), VS-203 (WebTrust) |

---

## 8. Approbation

| Rôle | Décision | Date | Signature |
|---|---|---|---|
| Direction de Vina IT Solution | ☐ Approuvée ☐ À reprendre | | |
| Architecte sécurité et ICP (propriétaire) | ☐ Approuvée ☐ À reprendre | | |

L'empreinte SHA-256 de la version approuvée est consignée au journal des opérations.
