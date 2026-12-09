# Analyse d'écart de préparation à l'audit des services de confiance

| Métadonnée | Valeur |
|---|---|
| Version | 0.1 |
| Statut | Projet |
| Date | 2026-12-06 |
| Propriétaire | Architecte sécurité et ICP |
| Relecture | Officier de sécurité ; auditeur interne |
| Story | VS-202 (jalon T3) |
| Registre associé | [constats.md](constats.md) |

**Aucun audit n'a eu lieu.** Ce document est une autoévaluation interne. Il ne vaut ni opinion d'un auditeur, ni
attestation de conformité, ni reconnaissance par un programme de confiance.

## 1. Objet et périmètre

| Élément | Contenu |
|---|---|
| Services évalués | ICP de Vina (racine hors ligne, AC « Signatures », AC « Infrastructure », autorité d'enregistrement, répondeur OCSP, CRL, publication) et VinaSign Time (TSA), tous portés par le service `confiance` ([VS-ADR-010](../../adr/VS-ADR-010-services-de-confiance-operes-par-vina.md)) |
| Hors périmètre | La plateforme VinaSign, sauf ce qui touche les cachets d'organisation (partition `cachets`, VS-171) et le chemin d'horodatage (VS-163) |
| Référentiel principal | WebTrust Principles and Criteria for Certification Authorities, version 2.2.x |
| Référentiel général | ETSI EN 319 401, § 5 à § 7 |
| Compléments | ETSI EN 319 411-1 (AC) et EN 319 421 (TSA), là où ils précisent EN 319 401 |
| Sources lues | VS-ADR-010 ; feuille de route ([09](../../architecture/09-Feuille-de-route-confiance.md)) ; suivi des stories ([08](../../architecture/08-Suivi-des-stories.md), VS-150 à VS-206) ; politiques 0.1 (`docs/conformite/politiques/`) ; procédures (`docs/exploitation/`) ; `infra/ceremonie/README.md` ; `confiance/src/main/resources/application.yml` ; scénarios `confiance/src/bdd/resources/fonctionnalites/**` ; `perf/SLI-SLO-SLA.md` ; `securite/` |
| Hors de ce document | L'analyse de risques et la déclaration d'applicabilité du SMSI (VS-201) sont dans `docs/conformite/smsi/`. Elles ne sont pas reprises ici ; les lignes qui en dépendent y renvoient |

La numérotation des critères suit WebTrust 2.2.x, EN 319 401, EN 319 411-1 et EN 319 421 dans leurs éditions
courantes. Elle est à confirmer contre l'édition que l'auditeur retiendra dans sa lettre de mission.

## 2. Méthode

### 2.1 Statuts

| Statut | Sens dans ce document |
|---|---|
| **Conforme** | Pratique écrite et mise en œuvre démontrée par une preuve vérifiable du dépôt (essai automatisé, scénario BDD). Reste à éprouver sur l'environnement de production par l'auditeur |
| **Partiel** | Une partie du contrôle existe (code, essai ou procédure écrite), mais il manque une pratique fixée, une mise en œuvre en production ou une preuve d'exécution |
| **Non conforme** | Le contrôle n'est ni défini ni mis en œuvre |
| **Non applicable** | Le contrôle vise une pratique que Vina n'exerce pas ; la politique le déclare |

### 2.2 État de fait au 2026-12-06

- Aucun service de confiance n'est en production. Le service `confiance` tourne sur SoftHSM2 en essai et en CI.
- Les HSM de production ne sont pas commandés (VS-153). La cérémonie de production de la racine n'a pas eu lieu.
- CP, DPC, PH et DPH sont à la version 0.1, statut « Projet — non en vigueur ».
- Aucun titulaire de rôle de confiance n'est nommé (jalon T0, 18 décembre 2026).
- Les contrôles logiciels sont prouvés par 62 classes d'essai et 53 scénarios BDD du module `confiance`, sous les
  portes de couverture et de mutation (`ci.sh`, étape 1b ; `.github/workflows/ci.yml`, job `confiance`).

Deux constats sont transverses et pèsent sur presque toutes les lignes : [CONST-001](constats.md) (HSM) et
[CONST-003](constats.md) (politiques non approuvées). Ils ne sont répétés que là où ils sont la cause directe de l'écart.

## 3. Synthèse

### 3.1 Statut par référentiel

| Référentiel | Lignes | Conforme | Partiel | Non conforme | Non applicable |
|---|---:|---:|---:|---:|---:|
| WebTrust for CAs 2.2.x | 40 | 2 | 29 | 6 | 3 |
| ETSI EN 319 401, § 5 à § 7 | 20 | 0 | 11 | 9 | 0 |
| ETSI EN 319 411-1 (compléments) | 6 | 0 | 6 | 0 | 0 |
| ETSI EN 319 421 (compléments) | 9 | 2 | 6 | 1 | 0 |
| **Total** | **75** | **4** | **52** | **16** | **3** |

### 3.2 Constats

| Gravité | Nombre | Ouverts | En cours |
|---|---:|---:|---:|
| Majeure | 15 | 14 | 1 |
| Mineure | 17 | 17 | 0 |
| Observation | 6 | 6 | 0 |
| **Total** | **38** | **37** | **1** |

### 3.3 Lecture

- **Le logiciel est en avance sur l'organisation.** Les quatre lignes conformes et la plupart des « Partiel » de
  l'intégrité du service (cycle de vie des certificats, statut, horodatage) tiennent à des contrôles codés et essayés.
  Les « Non conforme » sont tous organisationnels : sécurité de l'information, personnel, locaux, actifs, cessation,
  conditions générales.
- **Les constats majeurs dépendent de trois décisions de T0** : commande des HSM, nomination des rôles, demande du PEN
  et réservation du nom de publication. Sans elles, aucune date d'audit ne tient.
- **Aucun audit ponctuel n'est possible avant T3.**

## 4. WebTrust for CAs 2.2.x

### 4.1 Principe 1 — Divulgation des pratiques de l'AC

| Réf. | Exigence (résumé) | Preuve existante | Statut | Écart | Constat |
|---|---|---|---|---|---|
| 1.1 | DPC publiée, structurée selon RFC 3647, décrivant les pratiques effectives | [dpc-icp-vina](../politiques/dpc-icp-vina.md) 0.1 ; `publier.sh` ; route `GET /politiques/{code}.pdf` (`03-publication-des-ancres.feature`) ; `PolitiquesRedigeesTest` | Partiel | Projet non approuvé ni publié ; OID absent ; nombreux points « À fixer » | CONST-003, CONST-002 |
| 1.2 | PC publiée, identifiée par un OID, cohérente avec les profils | [pc-icp-vina](../politiques/pc-icp-vina.md) 0.1 | Partiel | Idem 1.1 | CONST-003, CONST-002 |

### 4.2 Gestion des pratiques de l'AC

| Réf. | Exigence (résumé) | Preuve existante | Statut | Écart | Constat |
|---|---|---|---|---|---|
| 2.1 | Autorité de gestion de la PC désignée, procédure d'approbation et de revue | DPC § 1.5.4 (procédure d'approbation et de publication) | Partiel | Comité de gestion des politiques non constitué ; aucune approbation tenue ; VS-ADR-010 encore « Proposé » | CONST-003, CONST-036 |
| 2.2 | Gestion de la DPC : revue périodique, versionnement, publication | Bloc de métadonnées et historique de chaque politique ; manifeste SHA-256 de `publier.sh` | Partiel | Cadence de revue non fixée ; aucune version en vigueur | CONST-003 |
| 2.3 | La DPC met en œuvre la PC sans contradiction | DPC organisée section par section en regard de la PC | Partiel | AC émettrice du certificat de TSA : « Infrastructure » (VS-ADR-010, DPC § 6.1.1) contre « Signatures » (`HierarchieAcTest`, `01-hierarchie-ac.feature`) | CONST-006 |

### 4.3 Principe 3 — Contrôles de l'environnement de l'AC

| Réf. | Exigence (résumé) | Preuve existante | Statut | Écart | Constat |
|---|---|---|---|---|---|
| 3.1 | Politique de sécurité approuvée, organisation de la sécurité, analyse de risques | Renvoi à `docs/conformite/smsi/` (VS-201, en cours) | Non conforme | Aucune politique de sécurité de l'information approuvée ; analyse de risques non arrêtée | CONST-015 |
| 3.2 | Inventaire et classification des actifs (HSM, cartes, supports, hôtes) | DPH § 7.3 renvoie au SMSI | Non conforme | Aucun inventaire tenu | CONST-029 |
| 3.3 | Personnel de confiance : vérifications, formation, rotation, sanctions, contrats | DPC § 5.3, PC § 5.3 : principes seulement | Non conforme | Exigences « À fixer » ; titulaires non nommés | CONST-012, CONST-013 |
| 3.4 | Sécurité physique et environnementale des locaux, du HSM racine et des coffres | DPC § 5.1 (scellés, coffres, deux sites) | Non conforme | Sites, contrôle d'accès, protection électrique, incendie, eau, destruction des supports non définis | CONST-011 |
| 3.5 | Procédures d'exploitation documentées, incidents, capacité, séparation des environnements | [hsm-production](../../exploitation/hsm-production.md), [plan-compromission](../../exploitation/plan-compromission.md), `infra/supervision/`, chart `infra/helm/confiance` (HPA, PDB) | Partiel | Gestion des incidents hors compromission et des vulnérabilités non écrite ; porte de capacité non exécutée en préproduction | CONST-030, CONST-027 |
| 3.6 | Accès logique : refus par défaut, authentification forte, moindre privilège | `ExpositionTest`, `01-connecteurs.feature` (mTLS, liste de clients, 403, 404) ; `SurfacePubliqueTest` ; `SecuriteConfianceTest` ; rôles au référentiel `role_operateur_confiance` | Partiel | MFA des rôles de confiance non livrée ; rôle de base sans `UPDATE` ni `DELETE` non provisionné | CONST-014, CONST-020 |
| 3.7 | Développement, maintenance et gestion des changements maîtrisés | Portes de `ci.sh` (couverture et mutation par classe, cliquet `--module confiance`), `ArchitectureTest`, pkilint en CI, Trivy et gitleaks (`deployer-vinasign.yml`), SBOM | Partiel | Approbation et traçabilité des changements de production non écrites | CONST-031 |
| 3.8 | Continuité et reprise, plan testé | Bascule semestrielle ([hsm-production § 5](../../exploitation/hsm-production.md)) ; restauration trimestrielle ([archivage-immuable § 4](../../exploitation/archivage-immuable.md)) ; [plan-compromission § 4](../../exploitation/plan-compromission.md) ; `DeuxSitesTsaIntegreTest` | Partiel | Aucun essai tenu ; sauvegarde de la base `confiance` non fixée ; [PRA](../../exploitation/PRA.md) non exercé ; registre d'exploitation non défini | CONST-018, CONST-010, CONST-035 |
| 3.8 (cessation) | Plan de cessation de l'AC : préavis, transfert des archives, destruction des clés | PC § 5.8 (principes) | Non conforme | DPC § 5.8 et DPH § 7.10 « À fixer » | CONST-019 |
| 3.9 | Surveillance et contrôle interne de la conformité | Sondes du statut (`01-sondes-du-statut.feature`, `SondesStatutIntegreTest`), alertes Prometheus ; vérification indépendante du journal (`JournalIntegreTest`) ; le présent document | Partiel | Revue interne périodique non fixée ; tests d'intrusion hors du service `confiance` | CONST-022, CONST-028 |
| 3.10 | Journalisation d'audit : événements, intégrité, conservation, revue | Journal chaîné, ajout seulement (`01-journal-des-operations.feature`, `JournalDomaineTest`, `JournalIntegreTest`) ; référentiel `type_operation_confiance` ; `releve_horloge` | Partiel | Durée de conservation non fixée ; ancrage temporel non livré ; revue non fixée ; rôle de base non restreint | CONST-007, CONST-020, CONST-021, CONST-022 |

### 4.4 Principe 2 — Intégrité du service : cycle de vie des clés de l'AC

| Réf. | Exigence (résumé) | Preuve existante | Statut | Écart | Constat |
|---|---|---|---|---|---|
| 4.1 | Génération des clés d'AC en module certifié, sous script, double contrôle et témoin, procès-verbal | `CeremonieCli` ([infra/ceremonie](../../../infra/ceremonie/README.md)) ; `01-ceremonie-de-cles.feature`, `CeremonieTest`, `CeremonieRefusTest` (témoin distinct, répétition exigée, preuve de possession) | Partiel | Cérémonie de production non tenue ; HSM absent ; attestation indépendante de la génération de la racine non prévue | CONST-016, CONST-001 |
| 4.2 | Stockage, sauvegarde et restauration des clés d'AC sous contrôle multipersonne | `ClePkcs11Test` (clé extractible refusée) ; [hsm-production § 4](../../exploitation/hsm-production.md) (quorum M de N) | Partiel | Aucun HSM ; aucune sauvegarde ni restauration essayée ; M et N non fixés | CONST-001, CONST-018 |
| 4.3 | Distribution intègre de la clé publique de l'AC aux parties utilisatrices | `GET /ac/{code}.cer`, `GET /ac/empreintes` ; `PublicationIntegreTest`, `03-publication-des-ancres.feature` | Partiel | Nom de publication non réservé ; racine de production inexistante | CONST-002 |
| 4.4 | Usage des clés d'AC limité à leur objet et à leur période | `ProfilCertificat`, `AutoriteEmettrice` (période, longueur de chemin, validité refusée plutôt que tronquée) ; racine non joignable (`01-hierarchie-ac.feature`) ; cadence de CRL refusée pour une AC hors ligne | Conforme | — | — |
| 4.5 | Archivage des clés d'AC en fin de vie | DPC § 4.12 (aucun séquestre) | Partiel | Sort des clés expirées (archivage ou destruction) non décrit | CONST-024 |
| 4.6 | Destruction des clés d'AC, sous double contrôle, attestée | PC § 5.8 (principe) | Non conforme | Procédure absente (DPC § 6.2.10, DPH § 10) | CONST-024 |
| 4.7 | Plan de compromission des clés d'AC, testé | [plan-compromission](../../exploitation/plan-compromission.md) ; script `crl-revocation-ac.exemple.json` ; `CeremonieRefusTest` | Partiel | Premier exercice non tenu ; objectifs de délai non fixés | CONST-009 |
| 4.8 | Cycle de vie du matériel cryptographique : réception, intégrité, maintenance, retrait | [hsm-production § 3](../../exploitation/hsm-production.md) (réception sous double contrôle, scellés consignés) | Partiel | Matériel non acquis ; certificat FIPS 140-3 absent ; inventaire non tenu | CONST-001, CONST-029 |
| 4.9 | Séquestre des clés d'AC | DPC § 4.12 : aucun séquestre ; `CKA_EXTRACTABLE=false` | Non applicable | — | — |
| 4.10 | Transport des clés d'AC (copies de sauvegarde entre sites, coffre hors site) | [hsm-production § 4](../../exploitation/hsm-production.md) (copie croisée, mouvements consignés) | Partiel | Procédure non exercée faute de matériel | CONST-001 |
| 4.11 | Changement et migration des clés d'AC | PC § 5.6 ; agilité des profils (VS-170) | Partiel | Calendrier de changement de clé des AC et de la racine non fixé ; procédure des délégués OCSP non écrite | CONST-023 |

### 4.5 Principe 2 — Intégrité du service : clés des abonnés

| Réf. | Exigence (résumé) | Preuve existante | Statut | Écart | Constat |
|---|---|---|---|---|---|
| 5.1 | Clé d'abonné générée par l'AC de façon sûre | Clé de cachet EC P-256 générée non extractible dans la partition `cachets` (VS-171) ; `ClesPkcs11ContratTest`, `ClePkcs11Test` | Partiel | VS-171 en cours ; MFA du déclencheur absente ; HSM absent | CONST-001, CONST-014 |
| 5.2 | Stockage, sauvegarde et restauration des clés d'abonné | Partition `cachets`, sauvegarde sous quorum ([hsm-production](../../exploitation/hsm-production.md)) | Partiel | Matériel non acquis | CONST-001 |
| 5.3 | Cycle de vie des cartes à puce remises aux abonnés | Aucune carte remise (DPC § 6.1.2) | Non applicable | — | — |
| 5.4 | Obligations de l'abonné sur l'usage de sa clé, portées par un accord | PC § 4.5, DPC § 4.5 | Partiel | Accord d'abonné et conditions générales non rédigés | CONST-004 |

### 4.6 Principe 2 — Intégrité du service : cycle de vie des certificats des abonnés

| Réf. | Exigence (résumé) | Preuve existante | Statut | Écart | Constat |
|---|---|---|---|---|---|
| 6.1 | Enregistrement : identité vérifiée, demande autorisée, décision par une personne distincte | DPC § 3.2.2 ; `01-approbation-des-demandes.feature`, `EnregistrementIntegreTest` (déposant ≠ approbateur, motif au référentiel) | Partiel | Pièces justificatives et liste de contrôle de l'opérateur non fixées ; MFA absente | CONST-017, CONST-014 |
| 6.2 | Renouvellement sans changement de clé | DPC § 4.6 : non pratiqué | Non applicable | — | — |
| 6.3 | Changement de clé de l'abonné | DPC § 3.3 (nouvelle clé `P30D` avant échéance, alerte à `P7D`) | Partiel | VS-171 en cours ; règle de nouvelle vérification de l'identité non fixée | CONST-017 |
| 6.4 | Émission : profil contrôlé, numéro de série imprévisible, traçabilité | `EmettreCertificatTest`, `FabriqueX509Test`, `HierarchieAcTest` (PKIX, pkilint sans erreur) ; série de 127 bits | Partiel | OID de politique absent ; profils EN 319 412-3 des cachets non fixés | CONST-002, CONST-032 |
| 6.5 | Remise du certificat à l'abonné par un canal authentifié | Remise en mTLS à la plateforme (DPC § 4.4) ; `ExpositionTest` | Conforme | — | — |
| 6.6 | Révocation : demande authentifiée, décision sous contrôle, délai déclaré | `01-double-controle-et-revocation.feature`, `RevoquerCertificatTest`, `ControleIntegreTest` (deux officiers, CRL d'urgence) | Partiel | Parcours de demande par l'abonné et délais de traitement non fixés | CONST-025 |
| 6.7 | Suspension et levée | Même scénario (suspension à un officier, levée à deux) | Partiel | Durée maximale de suspension non fixée | CONST-025 |
| 6.8 | Information sur le statut : CRL et OCSP disponibles, intègres, à jour | `02-listes-de-revocation.feature` (`openssl crl -verify`), `01-repondeur-ocsp.feature` (`openssl ocsp`, `unknown` jamais `good`), `CrlIntegreTest`, `OcspIntegreTest` | Partiel | URL OCSP absente de l'AIA ; cadences de production non fixées ; disponibilité non mesurée | CONST-005, CONST-026, CONST-027 |

### 4.7 Principe 2 — Intégrité du service : certificats des AC subordonnées

| Réf. | Exigence (résumé) | Preuve existante | Statut | Écart | Constat |
|---|---|---|---|---|---|
| 7.1 | Émission et révocation des certificats d'AC subordonnées sous contrôle de la racine | Cérémonie : preuve de possession exigée ; révocation par la CRL de la racine (`CeremonieRefusTest`) ; `AutoriteEmettrice` interdit à une émettrice de créer une AC (`01-hierarchie-ac.feature`) | Partiel | Cérémonie de production non tenue ; AC émettrice de la TSA à trancher | CONST-016, CONST-006 |

## 5. ETSI EN 319 401, § 5 à § 7

| Réf. | Exigence (résumé) | Preuve existante | Statut | Écart | Constat |
|---|---|---|---|---|---|
| § 5 | Analyse de risques documentée, mesures choisies, risques résiduels acceptés par la direction | Renvoi à `docs/conformite/smsi/` (VS-201) | Non conforme | Non arrêtée ni approuvée | CONST-015 |
| § 6.1 | Déclaration des pratiques du prestataire | DPC et DPH 0.1 | Partiel | Non approuvées ni publiées | CONST-003 |
| § 6.2 | Conditions générales publiées pour abonnés et parties utilisatrices | PH, PC § 9 : « À fixer » | Non conforme | Responsabilité, limites, tarifs, différends non rédigés | CONST-004 |
| § 6.3 | Politique de sécurité de l'information approuvée par la direction | Renvoi à `docs/conformite/smsi/` | Non conforme | Absente | CONST-015 |
| § 7.1.1 | Fiabilité de l'organisation : ressources financières, assurance, non-discrimination | PH : assurance « À fixer » (T0) | Non conforme | Couverture de responsabilité et ressources non démontrées | CONST-004 |
| § 7.1.2 | Séparation des tâches | `ControleDomaineTest`, `EnregistrementDomaineTest`, `CeremonieDomaineTest` (proposeur ≠ approbateur, déposant ≠ décideur, témoin ≠ exécutant, auditeur sans pouvoir) | Partiel | Liste des cumuls interdits non fixée ; rôles non pourvus | CONST-013 |
| § 7.2 | Ressources humaines : compétence, vérifications, formation, sanctions | — | Non conforme | Rien de défini | CONST-012 |
| § 7.3.1 | Inventaire et propriétaire de chaque actif | — | Non conforme | Rien de tenu | CONST-029 |
| § 7.3.2 | Manipulation, transport et destruction des supports | — | Non conforme | Rien de défini | CONST-029 |
| § 7.4 | Contrôle d'accès : moindre privilège, authentification forte, revue des droits | mTLS et refus par défaut (VS-151) ; registre `habilitation_operateur` (expiration vérifiée) | Partiel | MFA ; rôle de base ; revue des habilitations | CONST-014, CONST-020 |
| § 7.5 | Contrôles cryptographiques : clés en module certifié, algorithmes à l'état de l'art | DPC § 6.1.5 ; `ClePkcs11Test` ; pkilint ; SHA-1 refusé (`PolitiqueHorodatageTest`) | Partiel | Module certifié non acquis | CONST-001 |
| § 7.6 | Sécurité physique et environnementale | — | Non conforme | Sites non définis | CONST-011 |
| § 7.7 | Sécurité de l'exploitation : changements, capacité, logiciels malveillants, correctifs | Portes de CI ; image non privilégiée ; Trivy ; porte `perf/horodatage.sh` | Partiel | Changements de production, correctifs, capacité mesurée | CONST-031, CONST-030, CONST-027 |
| § 7.8 | Sécurité du réseau : segmentation, durcissement, analyses de vulnérabilité, tests d'intrusion | Deux connecteurs (`ConnecteurPublicTest`), réseau isolé (VS-ADR-010), `surface-publique-confiance.json` | Partiel | Aucun test d'intrusion ni analyse dynamique du service `confiance` | CONST-028 |
| § 7.9 | Gestion des incidents et des vulnérabilités : détection, réponse, notification | Alertes (horloge, sondes) consignées au journal ; plan de compromission | Partiel | Procédure générale d'incident, délais de notification et traitement des vulnérabilités non écrits ; exercice non tenu | CONST-030, CONST-009 |
| § 7.10 | Collecte et conservation des preuves d'exploitation, horodatées | Journal chaîné ; `releve_horloge` ; procès-verbaux de cérémonie signés | Partiel | Durées non fixées ; ancrage temporel absent ; jetons émis non consignés | CONST-007, CONST-021, CONST-034 |
| § 7.11 | Continuité d'activité, plans testés | Procédures de bascule, de restauration et de reprise | Partiel | Aucun essai tenu | CONST-018, CONST-010 |
| § 7.12 | Plan de cessation tenu à jour | — | Non conforme | Absent | CONST-019 |
| § 7.13 | Conformité légale, protection des renseignements personnels | [EFVP](../EFVP-VinaSign.md) ; aucun renseignement personnel au journal (`JournalDomaineTest`, scénario dédié) | Partiel | Avis juridique (VS-205) non obtenu | CONST-004 |
| § 7.14 | Chaîne d'approvisionnement (édition 3.1.1) | SBOM publiée, Trivy, gitleaks | Partiel | Évaluation des fournisseurs de HSM, de stockage et de temps non faite | CONST-038 |

## 6. Compléments

### 6.1 ETSI EN 319 411-1 (AC)

| Réf. | Exigence (résumé) | Preuve existante | Statut | Écart | Constat |
|---|---|---|---|---|---|
| § 6.1 | Dépôt public disponible en continu : certificats d'AC, CRL, conditions | Routes publiques motivées (VS-175) ; `PublicationIntegreTest` | Partiel | Nom de publication et frontal public absents (T0, T1) | CONST-002 |
| § 6.2.2 | Validation de l'identité de l'organisation sur pièces | DPC § 3.2.2 (inscription, DNS, validation, AE) | Partiel | Pièces et liste de contrôle non fixées | CONST-017 |
| § 6.3.9, § 6.3.10 | Révocation traitée dans un délai déclaré ; statut disponible en continu | Double contrôle ; OCSP sans état, plusieurs instances | Partiel | Délais non déclarés ; AIA sans OCSP ; disponibilité non mesurée | CONST-025, CONST-005, CONST-027 |
| § 6.4.5 | Journaux conservés pour la durée de la preuve | Journal chaîné | Partiel | Durée non fixée | CONST-007 |
| § 6.5.1 | Génération des clés d'AC sous double contrôle, attestée | Outil de cérémonie | Partiel | Cérémonie de production et attestation indépendante à venir | CONST-016 |
| § 6.6 | Profils selon EN 319 412 | pkilint sans erreur (VS-170) | Partiel | `organizationIdentifier` et QCStatements des cachets (EN 319 412-3) non fixés ; AIA sans OCSP | CONST-032, CONST-005 |

### 6.2 ETSI EN 319 421 (TSA)

| Réf. | Exigence (résumé) | Preuve existante | Statut | Écart | Constat |
|---|---|---|---|---|---|
| § 7.6.2 | Clé de la TSU générée en module certifié, sous double contrôle | Partition `tsa` ; `ClePkcs11Test` | Partiel | HSM absent ; algorithme de la première TSU non fixé | CONST-001, CONST-037 |
| § 7.6.4 | Certificat de la TSU émis par une AC désignée, profil EN 319 422 | `03-renouvellement-de-cle.feature`, `HierarchieAcTest` (`timeStamping` critique seul) | Partiel | AC émettrice incohérente | CONST-006 |
| § 7.6.5 | Renouvellement de la clé de la TSU avant la fin de son usage | Période d'usage `P365D` < validité `P1095D` ; chevauchement (`RotationDesUnitesTest`, `03-renouvellement-de-cle.feature`) | Conforme | — | — |
| § 7.6.7 | Fin de vie de la clé de la TSU : retrait, destruction | La TSA cesse de signer hors période d'usage | Partiel | Destruction non décrite | CONST-024 |
| § 7.7.1 | Jeton conforme RFC 3161 et EN 319 422, OID de politique | `TsaIntegreTest` (`openssl ts -verify`), `ProtocoleRfc3161Test`, `01-vinasign-time.feature` | Partiel | OID absent ; vérification pyHanko sur la TSA de service non faite | CONST-002, CONST-008 |
| § 7.7.2 | Synchronisation avec UTC dans l'exactitude déclarée ; refus hors tolérance ; détection consignée | `02-temps-trace-a-utc.feature`, `HorlogeSurveilleeTest`, `ChronyTest`, `SynchronisationDomaineTest` (trois sources NTS, tolérance ≤ exactitude, refus `timeNotAvailable`, alerte au journal) | Conforme | Traçabilité à UTC(k) à documenter | CONST-033 |
| § 7.12 | Preuves : événements de clé et de synchronisation conservés | `releve_horloge`, journal | Partiel | Durées non fixées ; registre des jetons émis non tenu | CONST-007, CONST-034 |
| § 7.13 | Continuité : compromission de la TSU, perte de synchronisation | DPH § 7.9 ; plan de compromission § 3.2 | Partiel | Exercice non tenu | CONST-009 |
| § 7.14 | Cessation de la TSA | DPH § 7.10 « À fixer » | Non conforme | Absent | CONST-019 |

## 7. Conclusion : dates d'audit réalistes

### 7.1 Ce qui empêche l'audit aujourd'hui

Au 2026-12-06, 15 constats majeurs sont ouverts. Un auditeur ne peut évaluer ni des contrôles sans matériel (HSM),
ni des pratiques non approuvées, ni des rôles sans titulaires. **Un audit ponctuel est impossible avant T3.**

### 7.2 Chemin critique

| Étape | Date | Constats levés | Condition |
|---|---|---|---|
| T0 — Décisions | 18 déc. 2026 | Engage CONST-001, CONST-002, CONST-013 ; prépare CONST-004 | HSM commandés, PEN demandé, nom réservé, rôles nommés, auditeur présélectionné, juriste mandaté |
| Engagement de l'auditeur | Mars 2027 | Prépare CONST-016 | Lettre de mission signée avant la cérémonie, pour qu'il l'atteste |
| Livraison et recette des HSM | Mars à avril 2027 (C8) | CONST-001 | Délai fournisseur de 8 à 12 semaines après T0 |
| Cérémonie de production | Avril à mai 2027 (C9) | CONST-016, CONST-006 | Répétition à blanc sur le même script |
| T2 — Indépendance en production | 4 juin 2027 | CONST-008, CONST-018 (premier essai de bascule), CONST-010 | — |
| SMSI, politiques 1.0, exercice de compromission | Mai à sept. 2027 | CONST-003, CONST-007, CONST-009, CONST-011, CONST-012, CONST-014, CONST-015, CONST-017, CONST-019 | Avis juridique VS-205 rendu |
| Revue de préparation de clôture | Septembre 2027 | Vérifie qu'aucun majeur n'est ouvert | Critère de T3 |
| T3 — Exploitation auditable | 30 sept. 2027 | — | — |

### 7.3 Recommandation

| Audit | Date recommandée | Justification |
|---|---|---|
| **Ponctuel** (point-in-time, VS-203) | **Date d'évaluation au 15 novembre 2027**, travaux sur place dans les deux semaines qui suivent | Six semaines d'exploitation après T3 : au moins un cycle complet de CRL, une revue mensuelle du registre, une revue du journal et un essai trimestriel de restauration à présenter. Conforme à la cible « T4 2027 » de la feuille de route |
| **Sur une période** (VS-203) | **Du 16 novembre 2027 au 15 mai 2028** (six mois), rapport attendu vers juillet 2028 | La période commence le lendemain de la date du ponctuel, pour ne laisser aucun trou de couverture. Elle doit contenir la cérémonie semestrielle de la CRL de la racine, un essai semestriel de bascule et deux essais trimestriels de restauration |
| Demande Adobe AATL (VS-204) | Après réception du rapport sur la période, soit à partir de l'été 2028 | Aucune annonce avant la décision de l'éditeur |

- **Règle de glissement** : tout retard d'une décision de T0, en particulier la commande des HSM, décale ces dates
  d'autant. Si les HSM ne sont pas recettés au 30 avril 2027, viser une date d'évaluation au plus tôt en
  janvier 2028.
- **Avant de figer la date**, tenir la revue de clôture de septembre 2027 avec l'auditeur interne. Si un constat
  majeur reste ouvert, reporter le ponctuel plutôt que de l'engager avec des réserves.

## 8. Historique

| Version | Date | Statut | Changement |
|---|---|---|---|
| 0.1 | 2026-12-06 | Projet | Première analyse d'écart ; 75 lignes évaluées, 38 constats ouverts au [registre](constats.md) |
