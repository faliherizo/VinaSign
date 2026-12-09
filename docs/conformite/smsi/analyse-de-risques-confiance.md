# Analyse de risques — services de confiance de VinaSign (SMSI)

| Métadonnée | Valeur |
|---|---|
| Code | `smsi-analyse-risques-confiance` |
| Version | 0.1 |
| Statut | **Projet** |
| Date | 2026-12-06 |
| Propriétaire | Architecte sécurité et ICP, pour le comité de gestion des politiques de Vina |
| Approbation | Direction de Vina IT Solution (§ 11) |
| Périodicité de revue (proposée) | **Annuelle**, et après tout changement majeur (§ 2.4) |
| Story | VS-201 (jalon T3) |
| Document associé | [Déclaration d'applicabilité](declaration-applicabilite-confiance.md) |
| Références | [VS-ADR-010](../../adr/VS-ADR-010-services-de-confiance-operes-par-vina.md) ; [feuille de route Confiance](../../architecture/09-Feuille-de-route-confiance.md) ; [PC](../politiques/pc-icp-vina.md), [DPC](../politiques/dpc-icp-vina.md), [PH](../politiques/ph-vinasign-time.md), [DPH](../politiques/dph-vinasign-time.md) ; [plan de compromission](../../exploitation/plan-compromission.md) |

## Historique des versions

| Version | Date | Statut | Changement |
|---|---|---|---|
| 0.1 | 2026-12-06 | Projet | Première analyse ; propositions pour les points « À fixer » des politiques qui renvoient à VS-201 |

Aucun nom de personne ni aucun hôte réel ne figure dans ce document. Les titulaires des rôles sont tenus au registre
hors dépôt.

---

## 1. Objet et périmètre

### 1.1 Objet

- Satisfaire l'exigence d'évaluation des risques d'ETSI EN 319 401 (§ 5) pour le prestataire de services de confiance
  qu'est Vina, et la clause 6.1.2 d'ISO/IEC 27001:2022 pour le SMSI du périmètre.
- Justifier les mesures retenues dans la [déclaration d'applicabilité](declaration-applicabilite-confiance.md).
- Faire accepter par la direction les risques résiduels, en distinguant l'état actuel (laboratoire, jalon T1) de
  l'état cible (production, jalons T2 et T3).

### 1.2 Périmètre

| Inclus | Composants |
|---|---|
| Service `confiance/` | Contextes `autorite` (AC émettrices en ligne, CRL, publication), `enregistrement` (AE), `statut` (OCSP), `horodatage` (VinaSign Time), `journal` (journal chaîné), `controle` (double contrôle), `ceremonie` (`CeremonieCli`), `exploitation` (sondes), `exposition` (connecteurs) |
| Racine hors ligne | HSM hors ligne, coffre, poste de cérémonie, scripts `infra/ceremonie/` |
| HSM en ligne | Un HSM réseau par site, partitions `ac`, `tsa`, `ocsp`, `cachets` ([hsm-production](../../exploitation/hsm-production.md)) |
| Deux sites | Site A et site B, chacun autonome (base, HSM, horloge) ; chart `infra/helm/confiance` |
| Temps | chrony et NTS (`infra/chrony/chrony.conf`), relevés conservés |
| Archivage immuable | MinIO à verrou d'objet en mode de conformité, deux sites, copie hors site ([archivage-immuable](../../exploitation/archivage-immuable.md)) |
| Publication | Routes publiques de `securite/donnees/surface-publique-confiance.json` |
| Supervision | `infra/supervision/` (json_exporter, règles Prometheus, tableau) |
| Frontière avec `serveur/` | Client mTLS de l'AE (contexte `confiance` de la plateforme), partition `cachets` et `ClePkcs11`, liste de confiance (`AncresDeConfiance`), vérification publique (VS-191, VS-192), appel de la TSA par `AutoritesHorodatage` |

| Exclu | Motif |
|---|---|
| Reste de la plateforme (enveloppes, signataires, portail) | Couvert par l'[EFVP](../EFVP-VinaSign.md), les tests d'intrusion `securite/` et le [PRA](../../exploitation/PRA.md) de la plateforme |
| Démonstration OVH et ICP OpenSSL (`deploy/ovh/icp`, `infra/bacs-a-sable/icp`) | Inaptes à la production par décision (VS-ADR-010) ; retirées au jalon T1 |
| Risque commercial « racine absente des magasins des logiciels tiers » | Risque d'affaires porté au registre de la feuille de route (§ 7), sans effet sur la sécurité de l'information |

---

## 2. Méthode

### 2.1 Démarche

La démarche suit ISO/IEC 27005:2022, approche par **scénarios** (événements et conséquences), appliquée au
périmètre du § 1.2.

| Étape ISO/IEC 27005 | Section |
|---|---|
| Établissement du contexte et des critères | § 1, § 2.2, § 2.3 |
| Identification des actifs essentiels et supports | § 3 |
| Identification des sources de menace | § 4 |
| Identification et analyse des scénarios (vraisemblance, gravité) | § 5 |
| Évaluation (comparaison aux critères d'acceptation) | § 6 |
| Traitement (réduire, éviter, transférer, accepter) | § 7 |
| Acceptation des risques résiduels | § 11 |
| Surveillance et revue | § 2.4 |

Chaque scénario est évalué trois fois :

1. **Brut** : sans aucune mesure de sécurité propre à VinaSign.
2. **Résiduel actuel** : avec les seules mesures **en place** au 2026-12-06, prouvées par un essai, un code ou une
   procédure du dépôt. Une mesure écrite mais jamais exercée réduit la gravité ou la vraisemblance d'un cran au plus.
3. **Résiduel cible** : après le plan de traitement (§ 7), au jalon indiqué.

### 2.2 Échelle de vraisemblance

| Niveau | Libellé | Définition |
|---|---|---|
| V1 | Rare | Exige des moyens d'un groupe avancé **et** la défaillance simultanée de plusieurs mesures indépendantes ; non observé dans le secteur sur dix ans |
| V2 | Possible | Exige des compétences ciblées ou la défaillance d'une seule mesure ; observé dans le secteur |
| V3 | Probable | À la portée d'un attaquant motivé ou d'une erreur courante ; attendu au moins une fois sur la durée de vie d'une AC (dix ans) |
| V4 | Quasi certaine | Attendu chaque année, par exemple un balayage ou une saturation d'une route publique |

### 2.3 Échelle de gravité

| Niveau | Libellé | Définition (le critère le plus défavorable l'emporte) |
|---|---|---|
| G1 | Limitée | Gêne sans perte de preuve ; aucun abonné touché ; retour à la normale en moins d'une heure |
| G2 | Significative | Service dégradé sur un site ou moins de quatre heures ; aucun certificat, jeton ou statut faux émis ; incident interne |
| G3 | Grave | Indisponibilité des deux sites au-delà de l'objectif, ou artefacts faux en nombre borné et révocables ; renseignements personnels exposés ; notification à des abonnés |
| G4 | Critique | Perte de confiance dans une clé d'AC, de racine ou de TSA ; preuves antérieures contestables ; réémission de la hiérarchie ; atteinte majeure à la réputation ou cessation |

### 2.4 Niveau de risque et critères d'acceptation

Niveau = vraisemblance × gravité.

| Produit | Niveau | Critère d'acceptation (proposé) |
|---|---|---|
| 1 à 3 | **Faible** | Accepté par le propriétaire du risque |
| 4 à 6 | **Moyen** | Accepté par la direction, avec surveillance |
| 8 à 9 | **Élevé** | Inacceptable en production : plan de traitement daté exigé ; toléré en laboratoire par décision explicite de la direction |
| 12 à 16 | **Critique** | Inacceptable ; traitement immédiat ou arrêt de l'activité concernée |

| Matrice | G1 | G2 | G3 | G4 |
|---|---|---|---|---|
| **V4** | 4 Moyen | 8 Élevé | 12 Critique | 16 Critique |
| **V3** | 3 Faible | 6 Moyen | 9 Élevé | 12 Critique |
| **V2** | 2 Faible | 4 Moyen | 6 Moyen | 8 Élevé |
| **V1** | 1 Faible | 2 Faible | 3 Faible | 4 Moyen |

**Revue (proposition qui tranche le point « À fixer » de la PH, § 6.1, et de la DPC).** L'analyse est revue :

- **une fois par an**, avant l'audit de préparation (VS-202) puis avant chaque audit annuel ;
- **après tout changement majeur** : nouveau service ou nouvelle AC ; changement d'algorithme, de HSM, de site,
  d'hébergeur ou de source de temps ; incident de sécurité de gravité G3 ou plus ; constat majeur d'audit ; écart
  relevé par l'exercice de compromission annuel ; passage d'un jalon (T2, T3, T4).

---

## 3. Actifs

### 3.1 Actifs essentiels

Besoins de sécurité sur quatre niveaux (1 faible à 4 critique) : **D** disponibilité, **I** intégrité,
**C** confidentialité, **P** preuve (traçabilité, imputabilité).

| ID | Actif essentiel | D | I | C | P | Commentaire |
|---|---|:-:|:-:|:-:|:-:|---|
| E1 | Émission de certificats (cachets d'organisation, délégués OCSP, unités TSA, puis certificats individuels VS-173) | 2 | 4 | 2 | 4 | Un certificat émis à tort engage Vina pour toute sa validité |
| E2 | Statut des certificats (OCSP, CRL) | 4 | 4 | 1 | 3 | Un statut faux « bon » valide une clé compromise |
| E3 | Horodatage VinaSign Time (jetons RFC 3161) | 3 | 4 | 1 | 4 | Preuve d'existence des signatures et des archives (PAdES-B-LTA) |
| E4 | Traçabilité : journal chaîné, procès-verbaux de cérémonie, relevés de synchronisation | 2 | 4 | 3 | 4 | Base de l'audit et de l'imputabilité |
| E5 | Publication des ancres, empreintes et politiques | 3 | 4 | 1 | 2 | Un tiers vérifie la racine par ses empreintes |
| E6 | Conservation des preuves (archives immuables, DSS) | 2 | 4 | 3 | 4 | Valeur probante à long terme (VS-194) |
| E7 | Données des abonnés (demandes, décisions, sujets de cachet, identifiants opaques) | 2 | 3 | 3 | 3 | Renseignements personnels limités aujourd'hui ; nom des personnes avec VS-173 |
| E8 | Validation des signatures (liste de confiance, VinaSign Verify) | 3 | 4 | 1 | 2 | Un faux verdict « valide » trompe une partie utilisatrice |

### 3.2 Actifs supports

| ID | Actif support | Porte | État au 2026-12-06 |
|---|---|---|---|
| S1 | Clé de la racine, HSM hors ligne, coffre, scellés | E1, E2, E5 | Procédure et outil prêts ; HSM non acquis (T0) |
| S2 | HSM réseau des sites A et B, partitions `ac`, `tsa`, `ocsp`, `cachets` | E1, E2, E3 | Gabarits `infra/hsm/` ; SoftHSM2 en CI ; matériel non acquis (VS-153) |
| S3 | Sauvegardes chiffrées des HSM, cartes du quorum M de N | S1, S2 | Procédure écrite, jamais exercée |
| S4 | Service `confiance` : code, image (`confiance/Dockerfile`), JVM, Bouncy Castle | E1 à E5 | Livré en laboratoire ; couverture et mutation à 100 % |
| S5 | Base PostgreSQL du schéma `confiance` : registre `certificat_emis`, `crl_publiee`, journal, demandes, opérations sensibles | E1, E2, E4, E7 | Livrée ; rôle applicatif restreint à appliquer (T1) |
| S6 | Temps : chrony, sources NTS, relevés (`ConservationReleves`) | E3 | Livré (VS-161) ; GNSS non prévu au backlog |
| S7 | Grappe Kubernetes par site, `NetworkPolicy`, `Ingress`, DNS public | E2, E3, E5 | Chart livré ; préproduction à deux sites non montée |
| S8 | Coffre des secrets : PIN de partitions, accès à la base | S2, S5 | Aujourd'hui `SecretProviderClass` au fournisseur `azure` (`infra/helm/confiance/templates/reseau.yaml`) |
| S9 | Stockage MinIO à verrou d'objet, deux sites, copie hors site | E6 | Adaptateur livré (VS-193) ; nœuds non acquis |
| S10 | Poste de cérémonie hors ligne, `CeremonieCli`, scripts et profils | S1, E1 | Livré (VS-154) ; poste à préparer |
| S11 | Plateforme `serveur/` : client mTLS de l'AE, `ClePkcs11`, `AutoritesHorodatage`, liste de confiance, Verify | E1, E3, E8 | Livrée ; écran du portail et MFA restants (VS-171) |
| S12 | Chaîne logicielle : dépôt, GitHub Actions, dépendances Maven, images de base, registre d'images | S4, S11 | SBOM, Trivy, gitleaks en place ; signature d'images non outillée |
| S13 | Personnel en rôles de confiance | Tous | Rôles définis ; titulaires à nommer (T0) |
| S14 | Supervision : sondes `SonderStatut`, alertes Prometheus | E2, E3 | Livrée (VS-182) |
| S15 | Locaux des sites A et B et du coffre hors site | S1, S2, S3 | Non définis (VS-153, T2) |

---

## 4. Sources de menace

| ID | Source | Motivation | Capacité |
|---|---|---|---|
| M1 | Attaquant externe opportuniste | Nuisance, extorsion | Faible à moyenne ; outils automatisés, saturation |
| M2 | Fraudeur ciblé, abonné ou demandeur malveillant | Obtenir un cachet au nom d'une organisation, antidater un document | Moyenne ; ingénierie sociale, faux documents |
| M3 | Groupe avancé ou étatique | Falsifier des preuves, usurper une AC | Élevée ; chaîne d'approvisionnement, temps, zéro-jour |
| M4 | Initié malveillant (officier, opérateur, administrateur) | Gain, vengeance, coercition | Élevée sur son périmètre d'habilitation |
| M5 | Erreur humaine (rôles de confiance, exploitation, développement) | Aucune | Selon le rôle |
| M6 | Fournisseur défaillant ou compromis (HSM, NTS, bibliothèques, hébergement, coffre) | Variable | Hors du contrôle de Vina |
| M7 | Événement accidentel ou naturel (sinistre, panne électrique, panne matérielle) | Aucune | — |

---

## 5. Scénarios de risque

Notation : **V** vraisemblance, **G** gravité. « Brut », « actuel » et « cible » suivent le § 2.1. Les mesures
existantes citent leur preuve ; une mesure sans preuve exécutable est marquée « procédure ».

### R01 — Compromission de la clé de la racine

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M4, M5 | S1, S3, S10 → E1, E2, E5 | V3 × G4 = **12 Critique** | V2 × G4 = **8 Élevé** | V1 × G4 = **4 Moyen** (T2) |

- **Mesures existantes**
  - Clé générée dans le module, sensible et non extractible ; toute autre clé est refusée
    (`infra/ceremonie/module-racine.exemple.cfg`, `CeremonieCli`, `CeremonieRefusTest`).
  - Racine jamais déclarée au service en ligne (`HierarchieAcTest`) ; elle ne sert qu'en cérémonie.
  - Production refusée sans répétition à blanc du même script ; témoin distinct de l'exécutant ; étiquette jamais
    écrasée (VS-154, `ceremonie/01-ceremonie-de-cles.feature`).
  - PIN saisi à la console, jamais en argument ni en variable (`infra/ceremonie/README.md`).
  - Révocation d'une AC par la CRL de la racine (`revocations`, `CeremonieRefusTest`) ; procédure de compromission
    de la racine (plan de compromission § 3.5).
- **Pourquoi le résiduel reste élevé** : HSM hors ligne non acquis, coffre, scellés et contrôle physique non
  définis, quorum M de N non constitué.
- **Traitement** : HSM hors ligne validé FIPS 140-3 niveau 3 (T0, VS-153) ; exigences des locaux et du coffre
  (§ 9, VS-153, T2) ; quorum M de N fixé (§ 9) ; cérémonie de production filmée et sous scellés numérotés (VS-154,
  T2) ; exercice de compromission « AC émettrice » (VS-206).

### R02 — Compromission de la clé d'une AC émettrice en ligne

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M4 | S2, S4, S5, S8 → E1, E2 | V3 × G4 = **12 Critique** | V2 × G4 = **8 Élevé** | V1 × G4 = **4 Moyen** (T2) |

- **Mesures existantes**
  - Clé non extractible et sensible exigée au démarrage (`ClePkcs11`, `ClePkcs11Test`, `ClesPkcs11ContratTest`) ;
    signature dans le module (`SignataireDuModule`, `SignataireDuModuleTest`).
  - Partition `ac` distincte des partitions `tsa`, `ocsp` et `cachets` (`infra/hsm/partition-ac.exemple.cfg`).
  - Émission seulement par l'AE, sur le connecteur interne mTLS à liste de clients (`ExpositionTest`,
    `exposition/01-connecteurs.feature`) ; connecteur public limité aux `@RoutePublique` (`SurfacePubliqueTest`).
  - Chaque certificat émis est inscrit au registre puis consigné avant d'être rendu (`EmettreCertificat`,
    `EmettreCertificatTest`, code `certificat-emis`).
  - Procédure de compromission d'AC émettrice : arrêt de l'émission, CRL de la racine hors cycle, nouvelle AC (plan
    de compromission § 3.4).
- **Pourquoi le résiduel reste élevé** : SoftHSM2 n'offre aucune barrière physique ; HSM de production non acquis ;
  PIN de partition dans un coffre infonuagique (R19).
- **Traitement** : HSM réseau validés FIPS 140-3 niveau 3 (VS-153, T2) ; exercice annuel de compromission
  (VS-206) ; coffre des PIN (R19).

### R03 — Compromission de la clé d'une unité d'horodatage (TSU)

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M4 | S2, S4 → E3, E6 | V3 × G4 = **12 Critique** | V2 × G4 = **8 Élevé** | V1 × G4 = **4 Moyen** (T2) |

- **Mesures existantes**
  - Clé de la TSU dans le module, certificat exigé avec le seul usage `timeStamping` critique et concordant avec la
    clé (`ProtocoleRfc3161`, `ProtocoleRfc3161Test`, `TsaIntegreTest`).
  - Période d'usage de la clé (`P365D`) plus courte que la validité (`P1095D`) ; plus aucune signature au-delà
    (`PeriodeUsageCle`, `UsageCleDomaineTest`, `RotationDesUnitesTest`, `horodatage/03-renouvellement-de-cle.feature`).
  - Retrait de l'unité, révocation à la date du premier instant suspect, renouvellement de l'horodatage des archives
    (plan de compromission § 3.2 ; VS-132).
- **Pourquoi le résiduel reste élevé** : même cause que R02 (HSM).
- **Traitement** : HSM (VS-153) ; registre des jetons émis pour borner les jetons à signaler (point ouvert de la DPH,
  VS-202, VS-205) ; premier exercice de compromission sur scénario « unité TSA » (VS-206, année 1).

### R04 — Compromission de la clé d'un délégué OCSP

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M4 | S2 → E2 | V3 × G3 = **9 Élevé** | V2 × G3 = **6 Moyen** | V1 × G3 = **3 Faible** (T2) |

- **Mesures existantes**
  - Validité courte `P90D` du délégué ; partition `ocsp` distincte.
  - Délégué vérifié au démarrage : émis par l'AC servie, `OCSPSigning`, concordance avec la clé du module
    (`ProtocoleRfc6960`, `ProtocoleRfc6960Test`).
  - La CRL fait foi : CRL hors cycle en cas de doute (plan de compromission § 3.3).
- **Traitement** : HSM (VS-153) ; procédure de renouvellement des délégués (point ouvert de la DPC 5.6.2, VS-180).

### R05 — Dérive ou manipulation de l'horloge de la TSA

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M5, M6 | S6 → E3, E2 | V3 × G4 = **12 Critique** | V1 × G4 = **4 Moyen** | V1 × G4 = **4 Moyen** |

- **Mesures existantes**
  - Au moins trois sources **authentifiées** (NTS) et un relevé frais exigés, sinon l'écart est inconnu
    (`ExigenceSynchronisation`, `SynchronisationDomaineTest`).
  - Tolérance jamais supérieure à l'exactitude déclarée, 100 ms en configuration ; refus `timeNotAvailable` hors
    tolérance (`PolitiqueHorodatage`, `PolitiqueHorodatageTest`) ; alerte `horloge-hors-tolerance` au journal.
  - Relevés conservés (`ConservationReleves`, `HorlogeIntegreTest`, `ChronyTest`) ;
    `horodatage/02-temps-trace-a-utc.feature` (quatre scénarios, dont `chronyc` muet).
  - chrony : `minsources 3`, `maxdistance 0.1`, secondes intercalaires sans recul (`infra/chrony/chrony.conf`).
  - CRL : publication suspendue si l'horloge recule (`PolitiqueCrl`, `CrlDomaineTest`).
- **Traitement** : récepteur GNSS par site (VS-ADR-010, « plus tard » : story à créer) ; NTS du CNRC à confirmer
  (jalon T0, DPH). La gravité reste G4 par nature : le refus d'émettre protège l'intégrité au prix de la
  disponibilité (voir R14).

### R06 — Émission frauduleuse par l'autorité d'enregistrement

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M2, M4 | S4, S5, S11 → E1 | V3 × G4 = **12 Critique** | V2 × G4 = **8 Élevé** | V1 × G4 = **4 Moyen** (T3) |

- **Mesures existantes**
  - Approbateur distinct du demandeur, au domaine et par contrainte en base (`PolitiqueEnregistrement`,
    `ApprobateurNonDistinct`, `EnregistrementDomaineTest`, `EnregistrementIntegreTest`).
  - Une demande ne se décide qu'une fois (`DemandeDejaDecidee`) ; refus motivé au référentiel
    `motif_refus_enregistrement` ; `enregistrement/01-approbation-des-demandes.feature` (cinq scénarios).
  - Preuve de possession de la clé par la demande PKCS#10 (`PreuveDePossessionPkcs10`).
  - Demande déposée seulement en mTLS par la plateforme (`AutoriteEnregistrementHttpTest`), après validation de
    l'inscription par un administrateur (VS-171, `CachetsOrganisationIntegreTest`).
  - Trace au journal de chaque dépôt et décision.
- **Pourquoi le résiduel reste élevé** : la vérification de l'identité de l'organisation et du représentant n'est
  pas fixée (PC 3.2, point « À fixer », VS-172, VS-205) ; pas de MFA côté plateforme (reste de VS-171) ; écran du
  portail absent.
- **Traitement** : procédure de vérification d'identité de l'organisation (VS-172, avis VS-205, T3) ; MFA des
  approbateurs (VS-171) ; contrôle a posteriori mensuel des émissions par l'auditeur interne (§ 9).

### R07 — Rupture ou altération du journal chaîné

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M4, M5 | S5 → E4 | V3 × G3 = **9 Élevé** | V2 × G3 = **6 Moyen** | V1 × G3 = **3 Faible** (T2) |

- **Mesures existantes**
  - Chaînage SHA-256 ; entrée modifiée, retirée ou rescellée hors chaîne détectée à son rang (`Entree`,
    `VerificationChaine`, `JournalDomaineTest`).
  - Déclencheur refusant `UPDATE`, `DELETE`, `TRUNCATE` ; export `GET /interne/v1/journal` recalculé par un
    vérificateur indépendant (`JournalIntegreTest`, `journal/01-journal-des-operations.feature`).
  - Détails contraints, conflit de rang relancé (`JournalApplicationTest`).
- **Limite** : un administrateur de la base peut retirer le déclencheur et recalculer toute la chaîne depuis un rang ;
  seul un ancrage externe le détecte.
- **Traitement** : ancrage périodique par un jeton VinaSign Time (reste de VS-155) ; rôle applicatif sans `UPDATE`
  ni `DELETE` au provisionnement (T1) ; revue du journal par l'auditeur interne (§ 9) ; sauvegarde de la base (§ 9).

### R08 — Indisponibilité d'un site

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M1, M6, M7 | S2, S5, S7 → E2, E3, E5 | V3 × G3 = **9 Élevé** | V2 × G3 = **6 Moyen** | V2 × G2 = **4 Moyen** (T2) |

- **Mesures existantes**
  - Deux sites autonomes, chacun repli de l'autre (`infra/helm/confiance/values-site-a.yaml`, `values-site-b.yaml`) ;
    repli de la plateforme `AutoritesHorodatage` sur les deux URL (VS-163, `infra/helm/vinasign/values-exemple.yaml`).
  - Numéros de série uniques sans coordination (`DeuxSitesTsaIntegreTest`, 960 jetons concurrents).
  - OCSP sans état ; une CRL par numéro quelle que soit l'instance (`crl_publiee`, `CrlIntegreTest`).
  - HPA, PDB, répartition par zone, sonde `/sante` (`infra/helm/confiance/templates/service.yaml`).
  - Sondes `SonderStatut` et alertes `StatutSondeEnAlerte` (VS-182, `exploitation/01-sondes-du-statut.feature`).
  - Essai de bascule semestriel (procédure, hsm-production § 5).
- **Traitement** : porte `perf/horodatage.sh` sur la préproduction à deux sites et basculement DNS Terraform (reste
  de VS-164, T2) ; premier essai de bascule consigné (T2).

### R09 — Perte ou panne d'un HSM

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M5, M6, M7 | S1, S2, S3 → E1, E2, E3 | V2 × G4 = **8 Élevé** | V2 × G4 = **8 Élevé** | V1 × G3 = **3 Faible** (T2) |

- **Mesures existantes** (procédure, jamais exercée)
  - Sauvegarde native chiffrée sous clé de domaine, restauration au même quorum M de N, copies croisées entre sites,
    copie de la racine au coffre hors site, essai de restauration trimestriel (hsm-production § 4).
  - Code indépendant du fabricant : même essai sur SoftHSM2 (`ClesPkcs11ContratTest`).
- **Pourquoi le résiduel reste élevé** : rien n'existe matériellement ; la perte de la racine sans sauvegarde rend
  impossible toute CRL de la racine.
- **Traitement** : acquisition (T0), première sauvegarde et restauration réussie sur HSM de recette, consignée (VS-153,
  T2) ; contrat de maintenance avec remplacement sous délai (§ 9).

### R10 — Falsification ou péremption des CRL et des réponses OCSP

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M4, M5 | S4, S5 → E2 | V3 × G4 = **12 Critique** | V2 × G3 = **6 Moyen** | V1 × G3 = **3 Faible** (T2) |

- **Mesures existantes**
  - CRL : aucune fenêtre sans CRL valide, numéro strictement croissant, suspension si l'horloge recule (`PolitiqueCrl`,
    `CrlDomaineTest`) ; signée dans le module, archivée en ajout seul (`PublierCrl`, `ArchiveCrlJdbc`) ;
    `openssl crl -verify` et `lint_crl` sans erreur (`HierarchieAcTest`).
  - OCSP : un numéro absent du registre rend `unknown`, jamais `good` ; fenêtre bornée ; une seule AC par requête ;
    nonce RFC 8954 (`PolitiqueOcsp`, `ProtocoleRfc6960Test`, `statut/01-repondeur-ocsp.feature` vérifié par
    `openssl ocsp`).
  - Sondes vérifiant la signature de la CRL et de la réponse OCSP, et l'échéance (`SonderStatut`, `SonderStatutTest`).
  - Côté plateforme, CRL et OCSP retenus seulement s'ils sont signés par l'émetteur ou son délégué
    (`DonneesRevocation`, VS-192).
- **Limite** : le registre `certificat_emis` est modifiable par le compte applicatif (la révocation l'écrit) ; une
  écriture directe en base change la réponse OCSP sans toucher aux clés.
- **Traitement** : rôle applicatif restreint et accès administrateur à la base sous double contrôle (T1) ; contrôle
  croisé quotidien registre ⇔ journal (`statut-certificat-change`) par l'auditeur ou une sonde (story à créer) ;
  `Cache-Control` RFC 5019 (reste de VS-180) ; URL OCSP dans l'AIA (écart VS-200).

### R11 — Déni de service sur la route publique `/tsa`

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M1, M3 | S7, S4 → E3, puis signature de la plateforme | V4 × G3 = **12 Critique** | V3 × G3 = **9 Élevé** | V2 × G2 = **4 Moyen** (T3) |

- **Mesures existantes**
  - Corps borné à 4 Kio, type `application/timestamp-query` exigé, 413 et 415 (`TsaControleur`, `TsaIntegreTest`) ;
    réponses sans état ni détail interne.
  - HPA de 2 à 6 répliques par site, deux sites ; porte `perf/horodatage.sh` (50 req/s, P95 ≤ 300 ms).
- **Pourquoi le résiduel reste élevé** : aucun quota ni limitation de débit (VS-165 à faire) ; aucune protection en
  amont de l'`Ingress` ; la plateforme appelle la TSA par cette même route publique
  (`VINASIGN_HORODATAGE_URL` = `…/tsa` des deux sites), donc une saturation publique bloque aussi le scellement.
- **Traitement** : quotas par organisation et limitation de débit des appels anonymes (VS-165, T3) ; route
  d'horodatage interne mTLS réservée à la plateforme, séparée de la route publique (story à créer, T2) ; filtrage
  volumétrique en amont des sites (choix d'exploitation, T2).

### R12 — Fuite de renseignements personnels des abonnés

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M1, M4, M5 | S5, S9, S11 → E7 | V2 × G3 = **6 Moyen** | V1 × G3 = **3 Faible** | V1 × G2 = **2 Faible** (T3) |

- **Mesures existantes**
  - Journal sans courriel, texte libre ni sujet de certificat ; valeur interdite refusée sans être recopiée
    (`Details`, `JournalDomaineTest`).
  - Personne désignée par un identifiant opaque transmis par la plateforme ; sujet d'un cachet = organisation.
  - Erreurs HTTP sans message ni trace (`SecuriteConfiance`, `SecuriteConfianceTest`) ; schéma de base propre.
  - Masquage des journaux de la plateforme (`MasqueRenseignements`, `MasqueRenseignementsTest`) ; gitleaks et
    Trivy (secrets) en CI.
- **Traitement** : EFVP du périmètre confiance avant VS-173 (certificats individuels portant un nom) ; durées de
  conservation (VS-205) ; chiffrement au repos de la base du schéma `confiance` documenté au provisionnement (T1).

### R13 — Menace interne d'un officier ou d'un opérateur

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M4 | S1 à S5, S13 → E1, E2, E4 | V3 × G4 = **12 Critique** | V2 × G4 = **8 Élevé** | V1 × G4 = **4 Moyen** (T3) |

- **Mesures existantes**
  - Opération sensible proposée puis approuvée par un second officier distinct, habilité, avant expiration ; nature,
    rôle et nombre au référentiel `nature_operation_sensible` (`ControleDomaineTest`, `ControleIntegreTest`,
    `controle/01-double-controle-et-revocation.feature`).
  - L'auditeur ne peut rien approuver (403) ; témoin ≠ exécutant en cérémonie ; demandeur ≠ approbateur à l'AE.
  - Quorum M de N pour administrer, sauvegarder ou restaurer un HSM (procédure).
  - Journal chaîné (R07).
- **Limites** : collusion de deux officiers ; suspension d'urgence à un seul officier (déni de service contre un
  abonné, assumé) ; aucune vérification d'antécédents, formation ni sanction définie.
- **Traitement** : propositions du § 9 (antécédents, formation, cumul interdit, rotation, sanctions) à appliquer à la
  nomination des titulaires (T0) ; revue du journal par l'auditeur (§ 9) ; MFA des rôles de confiance (VS-171).

### R14 — Défaillance d'un fournisseur NTS

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M6 | S6 → E3, puis signature de la plateforme | V3 × G3 = **9 Élevé** | V3 × G3 = **9 Élevé** | V1 × G3 = **3 Faible** (T2) |

- **Constat** : `infra/chrony/chrony.conf` déclare **exactement trois** sources NTS ; les deux sources du CNRC sont
  sans NTS. `ExigenceSynchronisation` exige trois sources authentifiées : la panne d'**un seul** fournisseur NTS
  arrête l'émission **sur les deux sites à la fois** (même configuration).
- **Mesures existantes** : refus sûr (`timeNotAvailable`) et alerte, sans jeton faux (R05) ; relevés conservés.
- **Traitement** : au moins cinq sources NTS d'opérateurs indépendants par site, dont si possible le CNRC
  (jalon T0) ; alerte dès qu'il reste moins de quatre sources retenues (`infra/supervision/`) ; GNSS par site (story à
  créer, T2).

### R15 — Compromission de la chaîne d'approvisionnement logicielle

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M6 | S12, S4, S11 → E1 à E5 | V3 × G4 = **12 Critique** | V2 × G4 = **8 Élevé** | V1 × G4 = **4 Moyen** (T2) |

- **Mesures existantes**
  - Aucune cryptographie maison : Bouncy Castle, SunPKCS11 (VS-ADR-010) ; vérification croisée par `openssl`,
    pkilint et pyHanko (VS-150, `HierarchieAcTest`).
  - SBOM CycloneDX embarquée et publiée (`.github/workflows/ci.yml`) ; Trivy (vulnérabilités, secrets,
    configuration Terraform et Helm) bloquant sur HIGH et CRITICAL ; gitleaks
    (`.github/workflows/deployer-vinasign.yml`) ; outils en image épinglée.
  - Couverture et mutation à 100 % sur `confiance`, cliquet (`qualite/cliquet.mjs --module confiance`), tests
    d'architecture (`ArchitectureTest`).
- **Écarts** : l'image `confiance` n'est ni construite ni signée par la CI ; l'image de base
  (`eclipse-temurin:21-jre-alpine`) n'est pas épinglée par empreinte ; la signature d'images (cosign) n'existe qu'en
  commentaire de `infra/terraform/registre.tf` ; aucune vérification d'admission des images ; micrologiciel HSM à
  vérifier à la réception.
- **Traitement** : construction, signature et vérification d'admission de l'image `confiance` ; images de base
  épinglées par empreinte ; vérification des sommes des dépendances Maven (story à créer, T2) ; réception des HSM
  sous double contrôle avec contrôle du micrologiciel (VS-153).

### R16 — Erreur de cérémonie

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M5 | S1, S10 → E1, E5 | V3 × G3 = **9 Élevé** | V2 × G3 = **6 Moyen** | V1 × G3 = **3 Faible** (T2) |

- **Mesures existantes**
  - Cérémonie entièrement scriptée, étapes dans l'ordre, attestation redemandée trois fois au plus, action jamais
    rejouée, preuve de possession des demandes d'AC (`ConduireCeremonie`, `ConduireCeremonieTest`,
    `CeremonieRefusTest`).
  - Profils lus de la configuration du service, pkilint sans erreur sur chaque certificat et chaque CRL
    (`ProfilCertificat`, `Pkilint`, `HierarchieAcTest`).
  - Procès-verbal canonique signé par la racine, empreinte reportée sur l'imprimé signé à la main.
- **Écarts** : AC émettrice du certificat de TSA divergente (« Infrastructure » dans VS-ADR-010, « Signatures » dans
  `HierarchieAcTest`) ; OID sous le PEN non attribués ; empreinte du procès-verbal non encore consignée au journal en
  ligne.
- **Traitement** : revue indépendante des profils avant la cérémonie de production (feuille de route § 7) ;
  correction de l'écart d'AC émettrice (VS-162) ; PEN IANA (T0) ; consignation du procès-verbal (VS-175).

### R17 — Usurpation de la plateforme sur le connecteur interne

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M4 | S11, S7 → E1, E2, E4 | V3 × G4 = **12 Critique** | V2 × G4 = **8 Élevé** | V1 × G4 = **4 Moyen** (T3) |

- **Mesures existantes** : mTLS avec liste de clients autorisés, client hors liste → 403, AC étrangère → échec TLS
  (`ExpositionTest`) ; `NetworkPolicy` limitant le connecteur interne à l'espace de noms de la plateforme.
- **Constat** : les personnes (demandeur, approbateur, officiers) sont désignées par un **identifiant opaque transmis
  par la plateforme** (DPC 5.2.3). Une plateforme compromise peut donc présenter deux identités distinctes et
  contourner l'approbation par une seconde personne, à l'AE comme au contrôle.
- **Traitement** : authentification forte des rôles de confiance vérifiable par le service `confiance` lui-même
  (assertion signée par le fournisseur d'identité avec `amr` MFA, ou console propre) ; story à créer avec le reste de
  VS-171 (T3).

### R18 — Perte ou altération de l'archive immuable

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M1, M4, M7 | S9 → E6 | V3 × G4 = **12 Critique** | V2 × G3 = **6 Moyen** | V1 × G3 = **3 Faible** (T2) |

- **Mesures existantes**
  - Mode de conformité avec date de conservation, écriture conditionnelle, effacement refusé même par la clé
    d'administration, compartiment sans verrou refusé au démarrage (`StockageS3Verrouille`,
    `StockageS3VerrouilleTest` sur un vrai MinIO).
  - Compte de service sans droit d'effacement ; réplication de site ; copie hebdomadaire chiffrée hors site ;
    exercice trimestriel (archivage-immuable § 2 à § 4).
  - Archive vérifiable hors ligne par son seul DSS (`PadesLtaTest`, VS-194).
- **Traitement** : acquisition des nœuds et premier exercice de restauration consigné (VS-193, T2) ; durée de
  conservation (VS-205).

### R19 — Compromission ou indisponibilité du coffre des données d'activation

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M6 | S8 → S2, S5 | V2 × G4 = **8 Élevé** | V2 × G3 = **6 Moyen** | V1 × G3 = **3 Faible** (T2) |

- **Constat** : les PIN des partitions `ac`, `tsa`, `ocsp` et l'accès à la base sont lus par une `SecretProviderClass`
  au fournisseur `azure` (`infra/helm/confiance/templates/reseau.yaml`). C'est un tiers infonuagique sur le chemin
  d'activation des clés, contraire à l'objectif de VS-ADR-010, et une dépendance de disponibilité au démarrage.
- **Mesures existantes** : PIN jamais dans un fichier ni un journal ; PIN effacé après usage (`ClePkcs11Test`) ; un
  PIN seul ne suffit pas sans accès réseau à la partition.
- **Traitement** : coffre auto-hébergé sur chaque site, ou authentification de partition propre au HSM retenu ;
  décision à T0, mise en œuvre à T2 (story à créer).

### R20 — Erreur de profil de certificat ou de CRL

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M5 | S4, S10 → E1, E5 | V3 × G3 = **9 Élevé** | V2 × G2 = **4 Moyen** | V1 × G2 = **2 Faible** (T3) |

- **Mesures existantes** : `ProfilCertificat` (domaine à 100 %) ; validité refusée plutôt que tronquée, longueur de
  chemin respectée (`AutoriteEmettrice`, `AutoriteDomaineTest`) ; pkilint sans erreur en CI (`HierarchieAcTest`).
- **Écarts** : profils ETSI EN 319 412-3 des cachets (VS-171) ; URL OCSP absente de l'AIA (écart relevé par VS-200).
- **Traitement** : profils ETSI (VS-171, VS-173) ; ajout de l'URL OCSP (VS-180) ; `lint_etsi_cert` en CI (VS-171).

### R21 — Faiblesse d'algorithme cryptographique

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M6 | S4 → E1, E3, E6 | V2 × G4 = **8 Élevé** | V1 × G4 = **4 Moyen** | V1 × G4 = **4 Moyen** |

- **Mesures existantes** : profils et algorithmes configurables (SHA-256/384/512, EC, RSA) ; SHA-1 refusé
  (`badAlg`, `PolitiqueHorodatageTest`) ; renouvellement de l'horodatage des archives (VS-132) ; procédure planifiée
  (plan de compromission § 3.6).
- **Traitement** : veille cryptographique semestrielle par l'architecte sécurité et ICP, consignée (§ 9) ; plan de
  migration post-quantique (ML-DSA) à inscrire au backlog quand les profils normalisés seront disponibles.

### R22 — Compromission du cachet d'une organisation (partition `cachets` de la plateforme)

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M4 | S2, S11 → E1, E6 | V3 × G3 = **9 Élevé** | V2 × G3 = **6 Moyen** | V1 × G3 = **3 Faible** (T2) |

- **Mesures existantes** : clé EC P-256 générée non extractible dans le module (VS-171,
  `CachetsOrganisationIntegreTest`) ; partition `cachets` distincte ; suspension d'urgence et CRL d'urgence aussitôt
  (VS-174) ; procédure § 3.1 du plan de compromission ; échéance et renouvellement signalés
  (`SuivreCachetsOrganisationTest`).
- **Traitement** : HSM (VS-153) ; usage du cachet de l'organisation à la signature sous contrôle d'accès de la
  plateforme (reste de VS-171).

### R23 — Altération de la liste de confiance ou faux verdict de VinaSign Verify

| Sources | Actifs | Brut | Résiduel actuel | Résiduel cible |
|---|---|---|---|---|
| M3, M4, M5 | S11 → E8 | V2 × G4 = **8 Élevé** | V1 × G4 = **4 Moyen** | V1 × G3 = **3 Faible** (T3) |

- **Mesures existantes** : liste versionnée en base, jamais le magasin de la JVM ; ajout et retrait tracés avec motif
  (`ListeDeConfianceDomaineTest`, `ListeDeConfianceApiTest`, `ModifierListeDeConfianceTest`) ; processus de
  validation d'ETSI EN 319 102-1 (`ProcessusValidation`, domaine à 100 %) ; oracle EU DSS, cinq cas concordants
  (`conformite/oracle-dss/`, étape 1c de `ci.sh`).
- **Traitement** : modification de la liste par double contrôle (story à créer) ; corpus de l'oracle étendu (reste de
  VS-192).

---

## 6. Matrice récapitulative

| ID | Scénario | Brut | Résiduel actuel | Option | Résiduel cible | Échéance |
|---|---|---|---|---|---|---|
| R01 | Compromission de la racine | 12 Critique | 8 Élevé | Réduire | 4 Moyen | T2 |
| R02 | Compromission d'une AC émettrice | 12 Critique | 8 Élevé | Réduire | 4 Moyen | T2 |
| R03 | Compromission d'une unité TSA | 12 Critique | 8 Élevé | Réduire | 4 Moyen | T2 |
| R04 | Compromission d'un délégué OCSP | 9 Élevé | 6 Moyen | Réduire | 3 Faible | T2 |
| R05 | Dérive ou manipulation d'horloge | 12 Critique | 4 Moyen | Réduire | 4 Moyen | T2 |
| R06 | Émission frauduleuse par l'AE | 12 Critique | 8 Élevé | Réduire | 4 Moyen | T3 |
| R07 | Rupture du journal | 9 Élevé | 6 Moyen | Réduire | 3 Faible | T2 |
| R08 | Indisponibilité d'un site | 9 Élevé | 6 Moyen | Réduire | 4 Moyen | T2 |
| R09 | Perte d'un HSM | 8 Élevé | 8 Élevé | Réduire, transférer (maintenance) | 3 Faible | T2 |
| R10 | Falsification CRL et OCSP | 12 Critique | 6 Moyen | Réduire | 3 Faible | T2 |
| R11 | Déni de service sur `/tsa` | 12 Critique | **9 Élevé** | Réduire | 4 Moyen | T3 |
| R12 | Fuite de renseignements personnels | 6 Moyen | 3 Faible | Réduire | 2 Faible | T3 |
| R13 | Menace interne d'un officier | 12 Critique | 8 Élevé | Réduire | 4 Moyen | T3 |
| R14 | Défaillance d'un fournisseur NTS | 9 Élevé | **9 Élevé** | Réduire | 3 Faible | T2 |
| R15 | Chaîne d'approvisionnement logicielle | 12 Critique | 8 Élevé | Réduire | 4 Moyen | T2 |
| R16 | Erreur de cérémonie | 9 Élevé | 6 Moyen | Réduire | 3 Faible | T2 |
| R17 | Usurpation de la plateforme (mTLS) | 12 Critique | 8 Élevé | Réduire | 4 Moyen | T3 |
| R18 | Perte de l'archive immuable | 12 Critique | 6 Moyen | Réduire | 3 Faible | T2 |
| R19 | Coffre des données d'activation | 8 Élevé | 6 Moyen | Éviter (coffre propre) | 3 Faible | T2 |
| R20 | Erreur de profil | 9 Élevé | 4 Moyen | Réduire | 2 Faible | T3 |
| R21 | Faiblesse d'algorithme | 8 Élevé | 4 Moyen | Réduire | 4 Moyen | Continu |
| R22 | Compromission d'un cachet d'organisation | 9 Élevé | 6 Moyen | Réduire | 3 Faible | T2 |
| R23 | Liste de confiance, faux verdict | 8 Élevé | 4 Moyen | Réduire | 3 Faible | T3 |

**Répartition du résiduel actuel** sur 23 scénarios :

| Résiduel actuel | G1 | G2 | G3 | G4 |
|---|---|---|---|---|
| **V3** | | | R11, R14 | |
| **V2** | | R20 | R04, R07, R08, R10, R16, R18, R19, R22 | R01, R02, R03, R06, R09, R13, R15, R17 |
| **V1** | | | R12 | R05, R21, R23 |

Soit **10 élevés** (R01, R02, R03, R06, R09, R11, R13, R14, R15, R17), **12 moyens** et **1 faible**. Aucun
résiduel cible n'excède « Moyen ».

---

## 7. Plan de traitement

| N° | Action | Risques | Story ou jalon | Porteur (rôle) | État |
|---|---|---|---|---|---|
| P01 | Commander deux HSM réseau validés FIPS 140-3 niveau 3 et un HSM hors ligne | R01, R02, R03, R04, R09, R22 | T0, VS-153 | Direction | Prévu |
| P02 | Installer, sauvegarder et restaurer les HSM sous quorum ; recette sur matériel | R02, R03, R09 | VS-153, T2 | Officier de sécurité | Prévu |
| P03 | Définir les locaux des sites et du coffre (zones, accès, environnement) — § 9 | R01, R09 | VS-153, T2 | Responsable de l'exploitation | Prévu |
| P04 | Cérémonie de production de la racine, profils revus par un tiers indépendant | R01, R16, R20 | VS-154, T2 | Maître de cérémonie | Prévu |
| P05 | Porter les sources NTS à cinq au moins par site, alerte sous quatre | R14, R05 | T0 (configuration), T2 | Responsable de l'exploitation | Prévu |
| P06 | Récepteur GNSS par site | R14, R05 | Story à créer, après T2 | Architecte sécurité et ICP | Prévu |
| P07 | Quotas et limitation de débit de `/tsa` | R11 | VS-165, T3 | Développement | Prévu |
| P08 | Route d'horodatage interne mTLS pour la plateforme | R11 | Story à créer, T2 | Développement | Prévu |
| P09 | Ancrage du journal par un jeton VinaSign Time | R07 | Reste de VS-155, T2 | Développement | Prévu |
| P10 | Rôle applicatif sans `UPDATE` ni `DELETE` ; accès administrateur à la base sous double contrôle | R07, R10 | T1 (provisionnement) | Responsable de l'exploitation | Prévu |
| P11 | Contrôle croisé registre ⇔ journal | R10 | Story à créer, T2 | Développement | Prévu |
| P12 | Authentification forte des rôles de confiance vérifiable par `confiance` | R17, R13, R06 | Reste de VS-171 et story à créer, T3 | Architecte sécurité et ICP | Prévu |
| P13 | Vérification d'identité de l'organisation et de son représentant | R06 | VS-172, VS-205, T3 | Comité de gestion des politiques | Prévu |
| P14 | Image `confiance` construite, signée et vérifiée à l'admission ; images de base épinglées par empreinte | R15 | Story à créer, T2 | Responsable de l'exploitation | Prévu |
| P15 | Coffre des PIN hors infonuagique tiers | R19 | Décision T0, mise en œuvre T2 | Architecte sécurité et ICP | Prévu |
| P16 | Vérifications d'antécédents, formation, cumul interdit, rotation, sanctions (§ 9) | R13 | T0 (nomination), VS-201 | Direction | Prévu |
| P17 | Porte de performance sur la préproduction à deux sites, basculement DNS, premier essai de bascule | R08 | Reste de VS-164, T2 | Responsable de l'exploitation | Prévu |
| P18 | Nœuds MinIO, premier exercice de restauration | R18 | VS-193, T2 | Responsable de l'exploitation | Prévu |
| P19 | Premier exercice de compromission et son procès-verbal | R01, R02, R03 | VS-206, T3 | Officier de sécurité | Prévu |
| P20 | Profils ETSI EN 319 412-3, URL OCSP dans l'AIA, AC émettrice de la TSA corrigée | R16, R20 | VS-171, VS-180, VS-162 | Développement | Prévu |
| P21 | EFVP du périmètre confiance avant les certificats individuels | R12 | Avant VS-173 | Responsable de la protection des renseignements personnels | Prévu |
| P22 | Double contrôle sur la modification de la liste de confiance | R23 | Story à créer, T3 | Développement | Prévu |
| P23 | Veille cryptographique semestrielle consignée | R21 | VS-201 (proposition), continu | Architecte sécurité et ICP | Prévu |
| P24 | Audit de préparation : suivi des constats de cette analyse | Tous | VS-202, T3 | Auditeur interne | Prévu |

---

## 8. Constats relevés pendant l'analyse

Écarts entre la documentation et le dépôt, à corriger ou à décider. Aucun n'a été corrigé ici (documentation seule).

| N° | Constat | Preuve | Risque |
|---|---|---|---|
| C1 | Les PIN des partitions sont servis par un coffre au fournisseur `azure`, alors que VS-ADR-010 exclut tout tiers infonuagique | `infra/helm/confiance/templates/reseau.yaml` | R19 |
| C2 | Exactement trois sources NTS pour un minimum de trois : une panne de fournisseur arrête les deux sites | `infra/chrony/chrony.conf`, `ExigenceSynchronisation` | R14 |
| C3 | La plateforme horodate par la route publique `/tsa` | `infra/helm/vinasign/values-exemple.yaml` | R11 |
| C4 | Les identités des rôles de confiance viennent de la plateforme ; une plateforme compromise contourne le double contrôle | DPC 5.2.3 | R17 |
| C5 | `NetworkPolicy` limitée à l'entrée : aucune restriction des sorties du service | `infra/helm/confiance/templates/reseau.yaml` | R15, R17 |
| C6 | Image `confiance` non construite ni signée par la CI ; image de base non épinglée par empreinte ; cosign seulement en commentaire | `.github/workflows/`, `confiance/Dockerfile`, `infra/terraform/registre.tf` | R15 |
| C7 | Le PRA décrit la plateforme sur Azure ; aucun PRA propre aux services de confiance hors des procédures HSM et archive | `docs/exploitation/PRA.md` | R08, R09 |
| C8 | Écarts déjà relevés par VS-200 : AIA sans URL OCSP ; AC émettrice du certificat de TSA divergente | DPC 7.1, PH 7.1.3 | R16, R20 |

---

## 9. Propositions pour les points « À fixer » qui renvoient à VS-201

Propositions soumises au comité de gestion des politiques ; elles entrent dans les politiques à leur version 1.0.

| Point ouvert | Source | Proposition |
|---|---|---|
| Périodicité de révision de l'analyse de risques | PH 6.1 | Annuelle et après tout changement majeur (§ 2.4) |
| Déclaration d'applicabilité | PH 6.4 | [declaration-applicabilite-confiance.md](declaration-applicabilite-confiance.md) |
| Inventaire des actifs | PH 7.3.2, DPH 7.3 | Le § 3.2 en est la liste de catégories ; l'inventaire nominatif (numéros de série, scellés, empreintes de certificats) est tenu au registre d'exploitation hors dépôt et revu à chaque cérémonie |
| Cumul de rôles interdit | DPC 5.2.4 | Une même personne ne cumule pas : officier de sécurité et auditeur ; opérateur d'enregistrement et officier de sécurité ; maître de cérémonie et témoin ; administrateur système des sites et officier de sécurité ; porteur de carte du quorum et administrateur système du même HSM |
| Vérification des antécédents | DPC 5.3, PC 5.3, PH 7.3.3, DPH 7.2 | Avant habilitation : identité, diplômes et expérience déclarés, références professionnelles, vérification d'absence d'antécédents judiciaires en lien avec l'emploi (cadre de la Charte des droits et libertés de la personne du Québec) ; renouvelée tous les cinq ans |
| Formation | idem | Initiale avant habilitation (politiques, plan de compromission, cérémonie, outils) ; continue annuelle ; participation à une répétition à blanc avant toute cérémonie de production ; registre des formations |
| Rotation | DPC 5.3 | Rôles d'officier de garde en rotation hebdomadaire ; revue des habilitations semestrielle |
| Sanctions et contrats | DPC 5.3 | Clause de confidentialité et de sécurité au contrat ; sanctions graduées par le processus disciplinaire de Vina ; retrait immédiat des habilitations et des cartes au départ |
| Fréquence de revue du journal par l'auditeur interne | DPC 5.4 | Vérification complète de la chaîne chaque semaine (export `GET /interne/v1/journal`) ; revue des opérations sensibles, émissions et révocations chaque mois ; procès-verbal de revue |
| Sauvegarde et rétention de la base du schéma `confiance` | DPC 5.5 | Sauvegarde complète quotidienne et journaux continus, chiffrés, sur l'autre site ; restauration éprouvée chaque trimestre avec l'exercice d'archive ; rétention alignée sur l'avis VS-205 |
| Locaux | PC 5.1, DPC 5.1, PH 7.3.4 | Trois zones (publique, exploitation, salle forte des HSM) ; accès à la salle forte à deux personnes, badge et second facteur, registre d'accès ; vidéosurveillance conservée 90 jours ; alimentation secourue, détection et extinction incendie adaptées, détection d'eau ; coffre ignifuge pour la racine et les cartes ; destruction des supports par broyage sous double contrôle |
| Cessation d'activité | DPC 5.8 | Principe : préavis aux abonnés et parties utilisatrices, transfert du registre, des CRL et du journal à une entité de conservation désignée, destruction des clés sous double contrôle avec procès-verbal ; texte final avec l'avis VS-205 |
| Veille cryptographique | Plan de compromission § 3.6 | Semestrielle, consignée ; déclenche une revue de l'analyse si un algorithme en usage est affaibli |
| Contrat de maintenance HSM | hsm-production § 6 | Remplacement sous délai garanti, sans retour au fabricant d'un module contenant des clés (destruction sur place) |

---

## 10. Hypothèses et limites

- L'analyse porte sur l'architecture cible de VS-ADR-010 et sur l'état du dépôt au 2026-12-06. Les mesures
  « procédure » n'ont jamais été exercées ; aucun HSM, site physique ni titulaire de rôle n'existe encore.
- Les vraisemblances sont des estimations d'experts, sans base statistique propre à Vina.
- Les objectifs de délai du plan de compromission sont des propositions, non fixés par le comité.
- Aucune certification ni évaluation de conformité n'a été obtenue ; ce document prépare l'audit de préparation
  (VS-202).

---

## 11. Acceptation des risques résiduels par la direction

La direction prend acte des risques résiduels du § 6. Les risques **élevés** ne sont pas acceptés pour la production :
ils sont tolérés pour la phase de laboratoire (jalon T1) seulement, sous réserve du plan du § 7.

| Décision | Risques | Accepté | Refusé | Commentaire |
|---|---|:-:|:-:|---|
| Tolérance en laboratoire (T1) des résiduels élevés | R01, R02, R03, R06, R09, R11, R13, R14, R15, R17 | ☐ | ☐ | |
| Acceptation des résiduels moyens, avec surveillance | R04, R05, R07, R08, R10, R16, R18, R19, R20, R21, R22, R23 | ☐ | ☐ | |
| Acceptation des résiduels faibles | R12 | ☐ | ☐ | |
| Approbation du plan de traitement (§ 7) | P01 à P24 | ☐ | ☐ | |
| Approbation des propositions du § 9 pour les politiques 1.0 | § 9 | ☐ | ☐ | |
| Mise en production (T2) subordonnée à des résiduels cibles atteints, sans risque élevé | Tous | ☐ | ☐ | |

| Rôle | Date | Signature |
|---|---|---|
| Direction de Vina IT Solution | | |
| Architecte sécurité et ICP (propriétaire du document) | | |
| Officier de sécurité | | |

L'empreinte SHA-256 de la version signée est consignée au journal des opérations.
