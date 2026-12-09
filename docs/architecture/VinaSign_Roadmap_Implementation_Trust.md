# VinaSign -- Feuille de route de mise en œuvre

## Plateforme de signature électronique et infrastructure internationale de confiance numérique

**Version :** 1.0\
**Date de référence :** 5 décembre 2026\
**Organisation :** Vina IT Solution\
**Marchés cibles :** Québec, Canada, Union européenne, puis marchés
internationaux\
**Horizon directeur :** 48 mois\
**Statut :** Document stratégique de planification -- à valider
juridiquement et techniquement

------------------------------------------------------------------------

## 1. Résumé exécutif

L'objectif est de faire évoluer VinaSign d'une plateforme de signature
électronique vers une offre complète de confiance numérique comprenant :

1.  **VinaSign Platform** : plateforme SaaS de signature, workflow,
    gestion documentaire, audit et intégration.
2.  **VinaSign Trust** : infrastructure de services de confiance pouvant
    être consommée par VinaSign et par des applications tierces.
3.  **VinaSign CA** : services d'autorité de certification et de gestion
    de certificats.
4.  **VinaSign Time** : services d'horodatage électronique.
5.  **VinaSign ID** : vérification d'identité et authentification.
6.  **VinaSign Verify** : validation de signatures, certificats et
    preuves cryptographiques.
7.  **VinaSign Archive** : conservation de documents et de preuves
    permettant la validation à long terme.

La stratégie recommandée est progressive : commercialiser d'abord la
plateforme en s'appuyant sur des prestataires de confiance existants,
puis développer une infrastructure CA/TSA propriétaire pour les usages
appropriés, avant d'entreprendre les démarches de reconnaissance ou de
qualification dans des juridictions ciblées.

**Principe fondamental :** développer une plateforme logicielle ne
confère pas automatiquement le statut d'autorité de certification, de
prestataire qualifié ou de prestataire autorisé pour une profession
réglementée. Chaque service et chaque juridiction doivent faire l'objet
d'une analyse juridique, réglementaire et technique spécifique.

Les estimations financières et les délais présentés sont des hypothèses
de planification, et non des soumissions de fournisseurs, des tarifs
officiels ou des garanties d'autorisation.

------------------------------------------------------------------------

## 2. Objectifs et résultats attendus

### 2.1 Objectifs commerciaux

-   Commercialiser une plateforme de signature électronique
    multi-tenant.
-   Offrir des API et SDK permettant à des applications tierces
    d'intégrer la signature et les services de confiance.
-   Répondre aux besoins d'organismes publics, municipalités,
    établissements de santé, entreprises et éditeurs SaaS.
-   Générer des revenus récurrents par abonnement, transaction,
    certificat, horodatage, validation et archivage.
-   Réduire progressivement la dépendance aux prestataires externes,
    sans compromettre la reconnaissance réglementaire.
-   Développer une présence commerciale au Canada et en Europe avant
    d'étendre l'offre à d'autres marchés.

### 2.2 Objectifs techniques

-   Architecture API-first, modulaire et multi-juridictionnelle.
-   Séparation stricte entre plateforme SaaS et zone de confiance
    cryptographique.
-   Gestion sécurisée du cycle de vie des certificats et des clés.
-   Support des formats et profils de signature pertinents, notamment
    PAdES, CAdES et XAdES selon les cas d'usage.
-   Horodatage conforme aux profils techniques applicables, notamment
    RFC 3161.
-   Vérification des chaînes de certification, de la révocation et des
    preuves de validation.
-   Conservation des éléments nécessaires à la validation à long terme.
-   Traçabilité, auditabilité, continuité et résilience.

### 2.3 Résultats attendus à 48 mois

-   VinaSign Platform en production et commercialisée.
-   Services Trust exploités dans un périmètre juridiquement défini.
-   CA/TSA interne opérationnelle pour des usages autorisés et
    maîtrisés, si l'analyse de risque et les autorisations le
    permettent.
-   Dossier de conformité documenté et audité.
-   Démarches de reconnaissance canadienne pertinentes entreprises.
-   Démarche QTSP européenne engagée pour un périmètre de services
    précis, sous réserve de l'évaluation de conformité et de la décision
    de l'autorité de supervision.
-   Réseau de partenaires et modèle commercial B2B international.

------------------------------------------------------------------------

## 3. Principes directeurs et décisions structurantes

  -----------------------------------------------------------------------
  ID                      Décision                Orientation
  ----------------------- ----------------------- -----------------------
  ADR-001                 Séparation des produits VinaSign Platform et
                                                  VinaSign Trust sont
                                                  deux domaines
                                                  indépendants, intégrés
                                                  par API

  ADR-002                 Cryptographie           Ne pas développer
                                                  d'algorithmes
                                                  cryptographiques maison

  ADR-003                 Clés privées            Les clés sensibles sont
                                                  protégées par HSM ou
                                                  mécanisme reconnu
                                                  adapté au niveau de
                                                  service

  ADR-004                 Root CA                 Autorité racine
                                                  conservée hors ligne,
                                                  avec cérémonies de clés
                                                  documentées

  ADR-005                 Multi-provider          La plateforme supporte
                                                  VinaSign Trust et des
                                                  prestataires tiers

  ADR-006                 Multi-juridiction       Chaque service est
                                                  associé à une
                                                  juridiction, une
                                                  politique et une chaîne
                                                  de confiance explicites

  ADR-007                 API-first               Tous les services sont
                                                  accessibles via des
                                                  contrats API versionnés

  ADR-008                 Séparation des          Développement, test,
                          environnements          préproduction et
                                                  production sont isolés

  ADR-009                 Validation              Une signature n'est pas
                                                  déclarée valide sur la
                                                  seule base de son
                                                  apparence visuelle

  ADR-010                 Qualification           Aucune communication
                                                  commerciale ne doit
                                                  présenter un service
                                                  comme qualifié ou
                                                  reconnu avant
                                                  l'obtention formelle du
                                                  statut applicable
  -----------------------------------------------------------------------

### 3.1 Distinctions à préserver

-   Une signature électronique simple n'est pas automatiquement une
    signature numérique cryptographique.
-   Une signature manuscrite dessinée sur écran constitue une donnée de
    signature; sa force probante dépend du contexte, du consentement, de
    l'identification, de l'intégrité et des preuves conservées.
-   Un certificat X.509 ne confère pas à lui seul un statut juridique
    qualifié.
-   Un horodatage interne n'est pas automatiquement un horodatage
    qualifié ou reconnu.
-   ISO 27001 et SOC 2 ne remplacent pas une qualification réglementaire
    de prestataire de services de confiance.
-   La reconnaissance d'un service dans une juridiction ne garantit pas
    sa reconnaissance dans toutes les autres.

------------------------------------------------------------------------

## 4. Portefeuille de produits et services

  -----------------------------------------------------------------------
  Produit                 Responsabilités         Principales interfaces
                          principales             
  ----------------------- ----------------------- -----------------------
  VinaSign Sign           Workflow, signature     REST API, SDK, Webhooks
                          tactile, approbation,   
                          délégation,             
                          notifications           

  VinaSign CA             Émission,               ACME ou API adaptées,
                          renouvellement,         CMP/EST selon besoin,
                          suspension et           interfaces RA
                          révocation de           
                          certificats             

  VinaSign ID             Vérification            OIDC, MFA, fournisseurs
                          d'identité,             d'identité
                          authentification,       
                          preuve d'identité       

  VinaSign Time           Jetons d'horodatage et  RFC 3161
                          politiques de temps     

  VinaSign Verify         Vérification            API, rapports de
                          cryptographique et      validation
                          validation des          
                          signatures              

  VinaSign Archive        Conservation des        API d'archivage,
                          documents et éléments   export, rapports
                          de preuve               

  VinaSign Trust Console  Administration          Accès privilégié
                          sécurisée, politiques,  fortement contrôlé
                          opérations et audit     
  -----------------------------------------------------------------------

### 4.1 Fonctionnalités de la plateforme de signature

-   Création et gestion des dossiers de signature.
-   Modèles de documents et formulaires.
-   Parcours séquentiels et parallèles.
-   Signature tactile, clic de consentement et signature cryptographique
    selon le niveau requis.
-   Authentification par courriel, SMS, MFA ou fournisseur d'identité.
-   Délégation et représentation.
-   Notifications et rappels.
-   Journal d'audit horodaté.
-   Gestion des versions documentaires.
-   API, SDK et webhooks.
-   Portail administrateur et portail signataire.
-   Export des preuves et rapports.
-   Gestion des politiques de conservation.

### 4.2 Fonctionnalités de confiance

-   Enregistrement des abonnés et vérification d'identité.
-   Émission et gestion de certificats.
-   Publication et consultation des informations de statut.
-   Révocation et suspension.
-   Horodatage.
-   Validation de signatures et de certificats.
-   Gestion des politiques de confiance.
-   Conservation des preuves cryptographiques.
-   Gestion des incidents et compromissions.
-   Rapports d'audit et de conformité.

------------------------------------------------------------------------

## 5. Architecture cible

### 5.1 Vue logique

``` text
Applications clientes
  |-- VinaSign Web / Mobile
  |-- SAD / VinaDesk / VinaFleet / applications tierces
  |-- SDK Java / .NET / JavaScript
              |
              v
API Gateway et couche d'identité
  |-- OAuth 2.0 / OpenID Connect
  |-- Authentification forte
  |-- Autorisation RBAC/ABAC
  |-- Isolation des tenants
  |-- Limitation de débit et protection API
              |
              v
VinaSign Platform
  |-- Signing Orchestrator
  |-- Workflow Service
  |-- Document Service
  |-- Notification Service
  |-- Tenant & Policy Service
  |-- Billing & Usage Service
              |
              v
Trust Service Gateway
  |-- Sélection du fournisseur selon juridiction/politique
  |-- VinaSign Trust
  |-- Prestataires externes
              |
              v
VinaSign Trust – zone de sécurité dédiée
  |-- CA / RA Service
  |-- TSA Service
  |-- Identity Proofing Adapter
  |-- Validation Service
  |-- OCSP / CRL
  |-- Long-term Preservation
  |-- Trust Policy Registry
              |
              v
Zone cryptographique protégée
  |-- Root CA hors ligne
  |-- Issuing CA
  |-- TSA signing keys
  |-- HSM
  |-- Cérémonies de clés et double contrôle
              |
              v
Données et preuves
  |-- PostgreSQL
  |-- Stockage objet chiffré et immuable
  |-- Journaux append-only
  |-- Sauvegardes et PRA
  |-- SIEM / supervision
```

### 5.2 Technologies indicatives

  -----------------------------------------------------------------------
  Domaine                             Technologies à évaluer
  ----------------------------------- -----------------------------------
  Frontend                            Angular, PWA

  Backend                             Java 21, Spring Boot

  API Gateway                         Spring Cloud Gateway ou produit
                                      spécialisé

  Identité                            Keycloak, Entra ID, fournisseurs
                                      eID

  Données transactionnelles           PostgreSQL

  Messagerie                          Kafka

  Stockage                            Azure Blob Storage ou équivalent

  PKI                                 EJBCA ou autre solution PKI
                                      éprouvée

  HSM                                 HSM certifié selon les exigences
                                      réglementaires et le niveau de
                                      sécurité

  Cryptographie Java                  Bouncy Castle et bibliothèques
                                      maintenues

  Signature PDF                       DSS (Digital Signature Services) ou
                                      composant évalué équivalent

  Horodatage                          TSA conforme au profil retenu, RFC
                                      3161

  Observabilité                       OpenTelemetry, Prometheus, Grafana

  Sécurité                            SIEM, EDR, gestion des
                                      vulnérabilités

  Déploiement                         Docker, Kubernetes, Terraform,
                                      CI/CD
  -----------------------------------------------------------------------

Les technologies sont des candidates à une étude de sélection. Leur
présence dans cette liste ne constitue pas une validation de conformité
ou une approbation réglementaire.

### 5.3 Zones de sécurité

**Zone 1 -- Internet et intégration** - WAF, protection DDoS, API
Gateway. - Authentification et limitation de débit. - Aucune exposition
directe des interfaces d'administration cryptographique.

**Zone 2 -- Applications SaaS** - Services métier et workflow. -
Isolation des tenants. - Données applicatives. - Appels vers Trust
Gateway avec authentification de service.

**Zone 3 -- Trust Services** - CA/RA, TSA, validation et publication des
statuts. - Accès réseau limité. - Identités de service dédiées. -
Journaux protégés.

**Zone 4 -- Cryptographie** - HSM. - Root CA hors ligne. - Accès
administratifs contrôlés. - Double contrôle et séparation des rôles. -
Cérémonies de génération, sauvegarde et rotation des clés.

**Zone 5 -- Données et continuité** - Stockage chiffré. - Coffre de
preuves. - Sauvegardes immuables. - Réplication selon la juridiction. -
Exercices de restauration et PRA.

### 5.4 Architecture multi-juridictionnelle

Chaque opération doit être associée explicitement à :

-   `tenantId`
-   `jurisdictionCode`
-   `trustProviderId`
-   `certificatePolicyId`
-   `signatureLevel`
-   `timestampPolicyId`
-   `dataResidencyRegion`
-   `retentionPolicyId`

Exemple de configuration :

``` json
{
  "tenantId": "organisation-001",
  "jurisdictionCode": "CA-QC",
  "trustProviderId": "TRUST-PROVIDER-CA-001",
  "signatureLevel": "ADVANCED",
  "timestampPolicyId": "TSA-CA-001",
  "dataResidencyRegion": "CANADA",
  "retentionPolicyId": "RETENTION-CA-001"
}
```

Les valeurs sont illustratives. Les niveaux de signature et les
politiques doivent être définis par l'analyse juridique et contractuelle
de chaque cas d'usage.

### 5.5 Contrats API prioritaires

  ------------------------------------------------------------------------
  API                                  Opérations
  ------------------------------------ -----------------------------------
  `/api/v1/signature-requests`         Créer, consulter, annuler une
                                       demande

  `/api/v1/documents`                  Déposer, télécharger, versionner

  `/api/v1/certificates`               Demander, consulter, renouveler un
                                       certificat

  `/api/v1/certificates/{id}/revoke`   Révoquer selon les autorisations

  `/api/v1/timestamps`                 Obtenir un jeton d'horodatage

  `/api/v1/validation`                 Valider une signature ou un
                                       certificat

  `/api/v1/identity-verifications`     Démarrer et consulter une
                                       vérification

  `/api/v1/archives`                   Archiver et récupérer une preuve

  `/api/v1/trust-providers`            Consulter les fournisseurs
                                       disponibles

  `/api/v1/webhooks`                   Configurer les notifications
  ------------------------------------------------------------------------

Les API de CA, TSA et opérations privilégiées doivent être isolées des
API publiques ordinaires, avec authentification mutuelle, autorisation
stricte, quotas et audit.

------------------------------------------------------------------------

## 6. Exigences réglementaires et parcours d'autorisation

### 6.1 Québec

Références et démarches à examiner :

-   Loi concernant le cadre juridique des technologies de l'information.
-   Loi sur la protection des renseignements personnels dans le secteur
    privé, telle que modifiée notamment par la Loi 25.
-   Règlement sur la signature officielle numérique du notaire.
-   Exigences de la Chambre des notaires du Québec pour les prestataires
    de services autorisés.
-   Exigences particulières des secteurs public, santé, financier et
    professionnel.
-   Obligations de conservation et de preuve propres aux documents
    concernés.

**Démarches :** 1. Obtenir un avis juridique sur les services que
VinaSign veut offrir. 2. Distinguer signature électronique générale et
signature officielle numérique notariale. 3. Contacter la Chambre des
notaires pour confirmer le processus, les critères et l'état actuel des
demandes. 4. Demander la version courante des exigences et du cahier des
charges. 5. Évaluer les conditions d'admissibilité de Vina IT Solution
et les exigences organisationnelles, financières, techniques et
opérationnelles. 6. Ne pas présenter VinaSign comme fournisseur autorisé
avant confirmation écrite.

Le processus d'homologation ou d'autorisation peut être modifié ou
suspendu. Sa disponibilité doit être vérifiée directement auprès de la
Chambre avant d'engager les dépenses correspondantes.

### 6.2 Canada fédéral

-   Étudier les exigences de la PKI du gouvernement du Canada.
-   Examiner le Canadian Federal PKI Bridge et les conditions de
    certification croisée.
-   Identifier le ministère ou organisme fédéral pouvant parrainer une
    demande si cette interopérabilité est nécessaire.
-   Distinguer interopérabilité gouvernementale et droit général de
    fournir des signatures électroniques commerciales.
-   Évaluer PIPEDA et les lois provinciales applicables selon les
    activités, les clients et les flux de données.

La certification croisée avec l'infrastructure fédérale n'est pas une
licence générale nécessaire pour exploiter une plateforme commerciale de
signature.

### 6.3 Union européenne -- eIDAS

Objectif à moyen terme : devenir QTSP pour un ou plusieurs services
précisément définis.

**Parcours indicatif :** 1. Sélectionner un État membre et déterminer la
structure d'établissement appropriée. 2. Choisir le service à qualifier
: émission de certificats, horodatage, validation, archivage ou autre
service prévu par le cadre applicable. 3. Analyser eIDAS, ses
modifications et les actes d'exécution applicables à la date de la
demande. 4. Construire les politiques et procédures conformément aux
normes ETSI pertinentes. 5. Sélectionner un organisme d'évaluation de
conformité accrédité (CAB). 6. Réaliser une analyse d'écart. 7. Corriger
les non-conformités et produire les preuves. 8. Réaliser l'évaluation de
conformité. 9. Soumettre le dossier à l'autorité de supervision. 10.
Obtenir la décision et l'inscription du service dans la Trusted List
applicable. 11. Maintenir les audits, la surveillance et les obligations
continues.

**Références techniques à examiner :** - ETSI EN 319 401 : exigences
générales pour les prestataires de services de confiance. - ETSI EN 319
411-1 : exigences de politique et de sécurité pour les prestataires de
certificats. - ETSI EN 319 411-2 : exigences applicables aux certificats
qualifiés. - ETSI EN 319 421 : exigences de politique et de sécurité
pour l'horodatage. - ETSI EN 319 422 : profils des jetons
d'horodatage. - ETSI EN 319 412 : profils de certificats. - ETSI EN 319
142 : profils de signature PDF PAdES.

Les versions applicables doivent être confirmées auprès du CAB et de
l'autorité de supervision. eIDAS 2.0 et les actes d'exécution doivent
être pris en compte dans la conception.

### 6.4 Autres juridictions

  -----------------------------------------------------------------------
  Territoire              Cadre à analyser        Orientation
  ----------------------- ----------------------- -----------------------
  États-Unis              ESIGN Act, UETA, règles Signature commerciale
                          sectorielles et         et partenariats
                          étatiques               

  Royaume-Uni             UK eIDAS et régime      Partenaire ou entité
                          britannique des trust   locale
                          services                

  Suisse                  ZertES et exigences     Partenaire ou
                          d'accréditation         qualification locale

  Australie               Electronic Transactions Signature commerciale
                          Acts et règles          
                          sectorielles            

  Madagascar              Loi sur les             Analyse du cadre
                          transactions            national
                          électroniques et        
                          réglementation locale   
  -----------------------------------------------------------------------

Ne pas annoncer une reconnaissance internationale générique. Définir une
matrice pays/service précisant le statut juridique, les restrictions,
les autorités compétentes, les exigences de données et les partenaires
requis.

------------------------------------------------------------------------

## 7. Sécurité, conformité et gouvernance

### 7.1 Référentiels et certifications à planifier

  -----------------------------------------------------------------------
  Référentiel                         Objectif
  ----------------------------------- -----------------------------------
  ISO/IEC 27001                       Système de management de la
                                      sécurité de l'information

  ISO/IEC 27017                       Contrôles de sécurité cloud

  ISO/IEC 27018                       Protection des données personnelles
                                      dans le cloud

  SOC 2 Type II                       Assurance de contrôles pour clients
                                      nord-américains

  ETSI EN 319 401                     Exigences générales TSP

  ETSI EN 319 411                     Exigences CA

  ETSI EN 319 421                     Exigences TSA

  FIPS 140-3                          Validation des modules
                                      cryptographiques lorsque requise
  -----------------------------------------------------------------------

ISO et SOC 2 ne confèrent pas le statut de QTSP ou d'autorité autorisée.

### 7.2 Fonctions organisationnelles

  Fonction                   Responsabilités
  -------------------------- -----------------------------------------
  Direction de programme     Budget, arbitrage, risques, partenaires
  Trust Services Officer     Gouvernance des services de confiance
  PKI Architect              Architecture CA/RA et politiques
  Security Officer / CISO    Sécurité et gestion des risques
  Compliance Officer         Conformité réglementaire
  Cryptographic Operations   HSM, clés et opérations sensibles
  Privacy Officer            Vie privée et protection des données
  DevSecOps                  Chaîne de livraison sécurisée
  Incident Response          Incidents, compromissions et continuité
  Auditeur indépendant       Vérification indépendante

La séparation des fonctions doit empêcher qu'une seule personne puisse
initier, approuver et exécuter une opération critique de production.

### 7.3 Documentation obligatoire ou à préparer

-   Certificate Policy (CP).
-   Certification Practice Statement (CPS).
-   Time Stamping Policy (TSP).
-   Time Stamping Practice Statement (TSPS).
-   Trust Service Policy.
-   Information Security Policy.
-   Key Management Policy.
-   Certificate Revocation Policy.
-   Identity Verification Policy.
-   Subscriber Agreement.
-   Relying Party Agreement.
-   Privacy Policy.
-   Data Retention and Destruction Policy.
-   Business Continuity Plan.
-   Disaster Recovery Plan.
-   Incident Response Plan.
-   Audit and Compliance Framework.
-   Procédures de cérémonies de clés.
-   Procédures de sauvegarde et restauration.
-   Procédures de gestion des vulnérabilités et correctifs.

### 7.4 Contrôles de sécurité minimum

-   MFA obligatoire pour les comptes privilégiés.
-   Accès administratifs temporaires et approuvés.
-   Authentification mutuelle entre services critiques.
-   Chiffrement en transit et au repos.
-   HSM et séparation des clés.
-   Double contrôle pour les opérations sensibles.
-   Root CA hors ligne.
-   Journalisation protégée contre l'altération.
-   Surveillance SIEM et alertes 24/7 selon le niveau de service.
-   Tests d'intrusion indépendants.
-   Analyse SAST, DAST, SCA et gestion des secrets.
-   Gestion des dépendances et SBOM.
-   Sauvegardes chiffrées et immuables.
-   Exercices PRA et tests de restauration.
-   Procédures de compromission et de révocation d'urgence.

------------------------------------------------------------------------

## 8. Feuille de route sur 48 mois

Les phases sont des objectifs indicatifs. Elles peuvent se chevaucher,
mais les décisions réglementaires et les jalons de sécurité constituent
des points de contrôle obligatoires.

### Phase 0 -- Cadrage stratégique et validation réglementaire

**Durée : mois 0 à 3**

**Objectifs** - Définir le périmètre commercial et juridique. - Choisir
les premiers cas d'usage. - Confirmer les exigences québécoises et
canadiennes. - Préparer la stratégie européenne. - Établir le budget et
la gouvernance.

**Travaux** - Cartographier les types de signatures et documents. -
Identifier les documents exclus ou soumis à des formalités
particulières. - Identifier les niveaux de preuve et d'identification
requis. - Consulter un avocat spécialisé en droit des technologies et
services de confiance. - Contacter la Chambre des notaires pour les
exigences actuelles. - Faire une première consultation avec des
fournisseurs CA, TSA, HSM et identité. - Sélectionner les juridictions
prioritaires. - Établir les hypothèses financières et le modèle de
revenus.

**Livrables** - Vision produit et périmètre. - Étude juridique
Québec/Canada. - Matrice juridiction/service. - Analyse de risques
initiale. - Architecture de contexte C4. - Budget préliminaire. -
Registre des décisions d'architecture. - Plan de consultation des
autorités et partenaires.

**Jalon G0 :** approbation du périmètre et du budget de conception.

### Phase 1 -- VinaSign Platform commercialisable

**Durée : mois 3 à 9**

**Objectif :** mettre en production une plateforme de signature sans
dépendre d'une CA propriétaire.

**Épics** 1. Gestion des tenants et organisations. 2. Gestion
documentaire et versionnement. 3. Workflow de signature. 4. Signature
tactile et consentement. 5. Authentification et MFA. 6. Journal d'audit.
7. Notifications et webhooks. 8. API et SDK. 9. Intégration de
prestataires externes. 10. Administration et facturation. 11. Archivage
et export des preuves. 12. Sécurité et observabilité.

**Travaux techniques** - Définir les contrats OpenAPI. - Développer les
services Spring Boot. - Développer les interfaces Angular. - Mettre en
place PostgreSQL et stockage objet. - Implémenter l'isolation
multi-tenant. - Intégrer les prestataires externes. - Implémenter les
formats de signature requis. - Développer le rapport de preuve. - Mettre
en place CI/CD et contrôles DevSecOps. - Réaliser tests fonctionnels,
charge, sécurité et reprise.

**Livrables** - VinaSign Platform MVP. - API documentées. - SDK
initial. - Portail administrateur et signataire. - Documentation
d'intégration. - Rapport de sécurité. - Environnement de production.

**Jalon G1 :** premier client pilote et validation du parcours complet
de signature.

### Phase 2 -- Fondation VinaSign Trust et laboratoire PKI

**Durée : mois 6 à 15**

**Objectif :** construire et tester les composants Trust sans exposer
prématurément une CA de production.

**Épics** 1. Architecture de sécurité Trust Zone. 2. Sélection de la
solution PKI. 3. Environnement HSM. 4. Laboratoire Root CA et Issuing
CA. 5. Registration Authority. 6. Gestion du cycle de vie des
certificats. 7. TSA RFC 3161. 8. OCSP et CRL. 9. Validation
cryptographique. 10. Politiques CP/CPS/TSP/TSPS. 11. Cérémonies de clés.
12. Audit des opérations.

**Travaux** - Réaliser une preuve de concept PKI. - Comparer solutions
PKI commerciales et open source. - Définir les profils de certificats. -
Définir les rôles et responsabilités. - Tester génération,
renouvellement, suspension et révocation. - Tester les jetons
d'horodatage. - Tester la validation de signatures et chaînes de
certification. - Simuler une compromission de clé. - Tester la
restauration et la continuité. - Faire réaliser une revue de conception
indépendante.

**Livrables** - Laboratoire PKI. - HSM de test et procédures. - CA/RA de
test. - TSA de test. - OCSP/CRL. - Politiques et procédures initiales. -
Rapport de tests cryptographiques. - Analyse d'écart de sécurité.

**Jalon G2 :** revue indépendante concluante avant toute décision de
production.

### Phase 3 -- Gouvernance, conformité et exploitation contrôlée

**Durée : mois 12 à 24**

**Objectif :** établir une exploitation professionnelle et démontrable.

**Épics** 1. Système de management ISO 27001. 2. Gestion des risques. 3.
Gouvernance des fournisseurs. 4. Gestion des incidents. 5. Continuité et
PRA. 6. Audit interne. 7. SOC 2 Type II, si pertinent commercialement.
8. Exploitation HSM. 9. Surveillance et gestion des vulnérabilités. 10.
Dossier réglementaire canadien.

**Travaux** - Définir le périmètre du SMSI. - Réaliser l'analyse de
risques. - Formaliser les contrôles et preuves. - Mettre en place les
processus de changement. - Réaliser les tests d'intrusion. - Organiser
les audits internes et externes. - Définir les SLA et procédures de
support. - Obtenir les avis juridiques et assurances nécessaires. -
Confirmer les exigences actuelles de la Chambre des notaires. - Évaluer
les conditions de reconnaissance et d'interopérabilité fédérale.

**Livrables** - SMSI documenté. - Déclaration d'applicabilité. -
Registre des risques. - Rapports d'audit. - Plan de continuité et PRA
testés. - Dossier de conformité canadien. - Décision formelle sur les
services pouvant être exploités.

**Jalon G3 :** autorisation interne de mise en production limitée, après
validation juridique, technique et indépendante.

### Phase 4 -- Qualification européenne ciblée

**Durée : mois 24 à 36**

**Objectif :** préparer et déposer un dossier de qualification pour un
service précis dans un État membre.

**Travaux** - Sélectionner le pays d'établissement. - Confirmer les
obligations de présence et d'organisation. - Choisir un CAB accrédité. -
Réaliser l'analyse d'écart eIDAS. - Sélectionner les services à
qualifier. - Mettre à jour CP/CPS/TSP/TSPS. - Vérifier les exigences
ETSI applicables. - Produire les preuves opérationnelles. - Réaliser
l'évaluation de conformité. - Traiter les non-conformités. - Déposer le
dossier à l'autorité de supervision.

**Livrables** - Stratégie d'établissement européenne. - Contrat ou
mandat avec le CAB. - Rapport d'analyse d'écart. - Dossier de
conformité. - Rapport d'évaluation. - Dossier soumis à l'autorité. -
Plan de surveillance et audits continus.

**Jalon G4 :** décision de l'autorité et inscription dans la Trusted
List, si approuvée.

### Phase 5 -- Expansion internationale

**Durée : mois 36 à 48**

**Objectif :** étendre l'offre par marché et par service, sans supposer
une reconnaissance universelle.

**Travaux** - Développer les partenariats américains. - Étudier le
régime britannique. - Étudier ZertES en Suisse. - Étudier l'Australie et
les marchés africains ciblés. - Établir les exigences de résidence et
transferts de données. - Mettre en place les adaptateurs de prestataires
locaux. - Développer les SDK et API internationaux. - Développer le
modèle de support multilingue. - Structurer les ventes B2B et les
partenariats SaaS.

**Livrables** - Matrice de conformité internationale. - Réseau de
partenaires. - API Trust internationales. - Contrats et SLA par
juridiction. - Plan de déploiement régional. - Modèle commercial et
financier consolidé.

**Jalon G5 :** expansion commerciale dans les territoires où le statut
et les partenariats nécessaires sont confirmés.

------------------------------------------------------------------------

## 9. Backlog produit et technique

### EPIC 1 -- Tenant Management

-   US-001 : En tant qu'administrateur, je peux créer une organisation.
-   US-002 : Je peux configurer les utilisateurs et rôles.
-   US-003 : Je peux définir la juridiction de l'organisation.
-   US-004 : Je peux définir la région de résidence des données.
-   US-005 : Je peux configurer le fournisseur Trust utilisé.

### EPIC 2 -- Signature Workflow

-   US-006 : Créer une demande de signature.
-   US-007 : Ajouter un ou plusieurs signataires.
-   US-008 : Définir un ordre séquentiel ou parallèle.
-   US-009 : Authentifier un signataire selon la politique.
-   US-010 : Recueillir le consentement.
-   US-011 : Signer tactilement ou cryptographiquement selon le cas.
-   US-012 : Générer le rapport de preuve.
-   US-013 : Annuler ou expirer une demande.

### EPIC 3 -- Document & Evidence

-   US-014 : Déposer et versionner un document.
-   US-015 : Calculer et conserver une empreinte cryptographique.
-   US-016 : Empêcher les modifications non autorisées.
-   US-017 : Exporter les preuves.
-   US-018 : Appliquer une politique de conservation.
-   US-019 : Tracer les accès et téléchargements.

### EPIC 4 -- Provider Integration

-   US-020 : Enregistrer un fournisseur Trust.
-   US-021 : Configurer les services disponibles par juridiction.
-   US-022 : Router une demande vers le fournisseur approprié.
-   US-023 : Gérer les erreurs et indisponibilités.
-   US-024 : Valider les réponses du fournisseur.
-   US-025 : Conserver la preuve et l'identifiant de transaction
    externe.

### EPIC 5 -- CA / RA

-   US-026 : Enregistrer une demande de certificat.
-   US-027 : Vérifier l'identité et les attributs requis.
-   US-028 : Approuver ou refuser une demande.
-   US-029 : Émettre un certificat selon une politique.
-   US-030 : Renouveler un certificat.
-   US-031 : Suspendre ou révoquer un certificat.
-   US-032 : Publier le statut et les informations de révocation.
-   US-033 : Tracer chaque opération privilégiée.

### EPIC 6 -- TSA

-   US-034 : Recevoir une requête d'horodatage.
-   US-035 : Valider la requête et l'algorithme accepté.
-   US-036 : Produire un jeton selon la politique.
-   US-037 : Signer le jeton dans le HSM.
-   US-038 : Conserver les métadonnées et preuves nécessaires.
-   US-039 : Superviser la source de temps et les écarts.

### EPIC 7 -- Verify

-   US-040 : Vérifier l'intégrité d'un document.
-   US-041 : Vérifier une signature PDF.
-   US-042 : Construire et vérifier la chaîne de certificats.
-   US-043 : Vérifier OCSP/CRL.
-   US-044 : Produire un rapport de validation compréhensible.
-   US-045 : Gérer les informations nécessaires à la validation à long
    terme.

### EPIC 8 -- Security & Compliance

-   US-046 : Appliquer MFA aux comptes privilégiés.
-   US-047 : Appliquer le principe du moindre privilège.
-   US-048 : Mettre en œuvre le double contrôle.
-   US-049 : Centraliser les journaux protégés.
-   US-050 : Détecter les opérations anormales.
-   US-051 : Gérer les incidents de sécurité.
-   US-052 : Tester les sauvegardes et le PRA.
-   US-053 : Produire les preuves d'audit.
-   US-054 : Gérer les vulnérabilités et les dépendances.

### EPIC 9 -- API, SDK et intégrations

-   US-055 : Publier OpenAPI.
-   US-056 : Fournir un SDK Java.
-   US-057 : Fournir un SDK JavaScript/TypeScript.
-   US-058 : Fournir des webhooks signés.
-   US-059 : Gérer les clés API et secrets clients.
-   US-060 : Appliquer quotas et limites.
-   US-061 : Fournir un environnement sandbox.

### EPIC 10 -- Billing & Operations

-   US-062 : Mesurer les transactions.
-   US-063 : Facturer par abonnement et consommation.
-   US-064 : Définir les quotas par tenant.
-   US-065 : Produire des rapports d'usage.
-   US-066 : Superviser les SLA.
-   US-067 : Gérer les demandes de support et incidents.

------------------------------------------------------------------------

## 10. Plan de tests et critères d'acceptation

### 10.1 Tests fonctionnels

-   Parcours de signature simple et multi-signataires.
-   Signature séquentielle et parallèle.
-   Refus, expiration, annulation et délégation.
-   Authentification et vérification d'identité.
-   Génération et export des preuves.
-   Intégration avec plusieurs prestataires.

### 10.2 Tests cryptographiques

-   Vérification de l'intégrité des documents.
-   Vérification des signatures et chaînes X.509.
-   Certificats expirés, suspendus ou révoqués.
-   Réponses OCSP et CRL.
-   Vérification des jetons RFC 3161.
-   Gestion des algorithmes et paramètres obsolètes.
-   Renouvellement des certificats et rotation des clés.
-   Validation de signatures à long terme.
-   Vérification des formats PAdES/CAdES/XAdES retenus.

### 10.3 Tests de sécurité

-   SAST, DAST, SCA et tests d'API.
-   Pentest externe et interne.
-   Tests d'isolation multi-tenant.
-   Tests d'accès privilégiés.
-   Tests de compromission de comptes.
-   Tests de segmentation réseau.
-   Tests de restauration et PRA.
-   Tests de résistance aux abus et déni de service.
-   Revue de configuration HSM.
-   Vérification des journaux et de leur intégrité.

### 10.4 Critères de mise en production

-   Aucun défaut critique ou élevé non accepté formellement.
-   Revue indépendante de l'architecture de sécurité.
-   Procédures d'exploitation approuvées.
-   Sauvegardes et restauration testées.
-   Surveillance et alertes opérationnelles.
-   Contrats et responsabilités juridiques validés.
-   Politiques de confiance approuvées.
-   Autorisations réglementaires obtenues lorsque requises pour le
    service concerné.

------------------------------------------------------------------------

## 11. Budget et modèle financier

### 11.1 Investissement initial indicatif

  ---------------------------------------------------------------------------
  Scénario                  Enveloppe estimative CAD Périmètre
  --------------------- ---------------------------- ------------------------
  A -- Plateforme avec          250 000 à 600 000 \$ SaaS, workflows, API,
  prestataires externes                              intégrations, sécurité

  B -- Plateforme +                      1,2 à 3 M\$ Scénario A, PKI, HSM,
  CA/TSA propriétaire                                TSA, validation, audits
  non qualifiée                                      

  C -- Préparation et                     3 à 8 M\$+ Infrastructure
  qualification                                      renforcée, qualification
  internationale                                     et expansion
                                                     multi-juridictionnelle
  ---------------------------------------------------------------------------

Ces enveloppes sont indicatives. Elles doivent être remplacées par des
estimations fournisseurs, une architecture dimensionnée, un plan de
ressources et des devis d'audit.

### 11.2 Décomposition indicative du scénario B

  Poste                                           Estimation CAD
  --------------------------------------- ----------------------
  Architecture et ingénierie PKI            100 000 à 200 000 \$
  Développement CA/RA                       150 000 à 300 000 \$
  HSM et infrastructure cryptographique     150 000 à 350 000 \$
  TSA et validation                         100 000 à 200 000 \$
  Intégration et développement logiciel     150 000 à 300 000 \$
  Sécurité et conformité                    150 000 à 300 000 \$
  Audits et tests indépendants               75 000 à 150 000 \$
  Documentation et procédures                50 000 à 100 000 \$
  Infrastructure, HA et PRA                 100 000 à 200 000 \$
  Réserve et imprévus                       175 000 à 400 000 \$
  **Total indicatif**                          **1,2 à 2,5 M\$**

Le scénario peut dépasser cette enveloppe selon la redondance, les
exigences HSM, le nombre de juridictions et les services qualifiés
visés.

### 11.3 Exploitation annuelle indicative

  Poste                                             Estimation CAD/an
  ----------------------------------- -------------------------------
  Équipe technique et PKI                        350 000 à 700 000 \$
  Sécurité et conformité                         100 000 à 200 000 \$
  Cloud et HSM                                    80 000 à 180 000 \$
  Audits et certifications                        50 000 à 120 000 \$
  Assurance cyber et responsabilité                30 000 à 80 000 \$
  Maintenance et continuité                       50 000 à 100 000 \$
  **Total**                             **660 000 à 1 380 000 \$/an**

Ces coûts n'incluent pas nécessairement toutes les taxes, frais
juridiques, frais d'établissement international, frais d'accréditation,
coûts variables d'identification et de communication ou coûts
commerciaux.

### 11.4 Hypothèse de volume initial

Scénario de dimensionnement commercial à valider :

  Indicateur                         Volume annuel
  ------------------------------ -----------------
  Documents                        55 000 à 65 000
  Signatures                               120 000
  Authentifications renforcées              10 000
  Appels API                               500 000
  Utilisateurs signataires                   1 300

Ce volume peut soutenir un pilote commercial de la plateforme. Il ne
justifie pas seul l'investissement dans une infrastructure de
certification qualifiée.

### 11.5 Modèle de revenus

  Service            Facturation envisageable
  ------------------ ------------------------------------
  VinaSign Sign      Abonnement et transactions
  VinaSign CA        Certificat émis, renouvelé ou géré
  VinaSign Time      Jeton d'horodatage
  VinaSign ID        Vérification d'identité
  VinaSign Verify    Validation
  VinaSign Archive   Volume, document et durée
  API Trust          Forfait et consommation

Prévoir une tarification distincte pour les services qualifiés, les
services non qualifiés, les frais de tiers et les niveaux de service.

### 11.6 Plan financier quinquennal à produire

Le modèle financier détaillé devra inclure : - CAPEX par phase. - OPEX
par année. - Salaires et charges. - Coûts HSM et renouvellement. -
Licences et support PKI. - Audits et évaluations. - Frais juridiques et
réglementaires. - Assurance. - Cloud, sauvegarde et PRA. - Coûts par
transaction. - Revenus récurrents et non récurrents. - Marge brute par
produit. - Seuil de rentabilité. - Scénarios prudent, central et
ambitieux. - Sensibilité aux volumes et au coût d'acquisition client.

------------------------------------------------------------------------

## 12. Ressources humaines et organisation du programme

### 12.1 Équipe initiale

  Rôle                                     Implication indicative
  ---------------------------------------- ------------------------
  Directeur de programme / Product Owner   1
  Architecte solution                      1
  Architecte sécurité / PKI                1
  Développeurs backend                     2 à 3
  Développeurs frontend                    1 à 2
  DevSecOps / Cloud                        1
  QA / automatisation                      1
  Analyste conformité                      0,5 à 1
  Conseiller juridique spécialisé          Mandat externe
  Auditeur indépendant                     Mandat externe

### 12.2 Équipe d'exploitation Trust

À mesure que l'activité de confiance devient opérationnelle : -
Responsable des services de confiance. - Opérateurs PKI. - Responsable
HSM et opérations cryptographiques. - Responsable sécurité. -
Responsable conformité. - Responsable vie privée. - Support et gestion
des incidents. - Auditeur indépendant.

Les rôles critiques doivent être séparés. Le nombre de ressources
dépendra du niveau de disponibilité, du périmètre réglementaire et des
obligations de surveillance.

------------------------------------------------------------------------

## 13. Gouvernance et jalons de décision

  -----------------------------------------------------------------------
  Comité                  Fréquence               Responsabilités
  ----------------------- ----------------------- -----------------------
  Comité de pilotage      Mensuel                 Budget, délais,
                                                  risques, arbitrages

  Comité architecture     Aux deux semaines       ADR, cohérence, dette
                                                  technique

  Comité sécurité         Mensuel                 Risques,
                                                  vulnérabilités,
                                                  incidents

  Comité conformité       Mensuel                 Obligations, preuves,
                                                  audits

  Comité opérations Trust Hebdomadaire en         Disponibilité,
                          exploitation            changements, incidents

  Revue indépendante      À chaque jalon majeur   Sécurité et conformité
  -----------------------------------------------------------------------

### Jalons de type Go / No-Go

-   **G0 :** périmètre juridique, commercial et financier approuvé.
-   **G1 :** plateforme SaaS validée avec un client pilote.
-   **G2 :** laboratoire PKI/TSA validé par une revue indépendante.
-   **G3 :** autorisation de production limitée, après validation
    juridique et opérationnelle.
-   **G4 :** dossier européen évalué et soumis; qualification uniquement
    après décision officielle.
-   **G5 :** expansion dans les marchés où les conditions locales sont
    confirmées.

Aucun jalon technique ne doit être interprété comme une autorisation
réglementaire.

------------------------------------------------------------------------

## 14. Indicateurs de performance (KPI)

### Produit

-   Nombre d'organisations actives.
-   Nombre de signataires actifs.
-   Nombre de documents et signatures.
-   Taux de complétion des workflows.
-   Taux d'échec des transactions.
-   Temps moyen de signature.
-   Disponibilité des API.

### Trust

-   Nombre de certificats émis et révoqués.
-   Délai de traitement des demandes.
-   Disponibilité OCSP/CRL.
-   Disponibilité TSA.
-   Taux de validation réussie.
-   Nombre d'incidents cryptographiques.
-   Temps de détection et de traitement des incidents.

### Sécurité et conformité

-   Vulnérabilités critiques ouvertes.
-   Délai de correction.
-   Résultats des audits.
-   Taux de réussite des tests PRA.
-   Nombre d'écarts de conformité.
-   Respect des délais de notification applicables.

### Finances

-   ARR et MRR.
-   Revenu moyen par tenant.
-   Coût par signature.
-   Coût par jeton d'horodatage.
-   Marge brute par service.
-   Coût d'acquisition client.
-   Taux de rétention.
-   Seuil de rentabilité.

------------------------------------------------------------------------

## 15. Risques majeurs et mesures d'atténuation

  -----------------------------------------------------------------------
  Risque                  Niveau                  Mesure
  ----------------------- ----------------------- -----------------------
  Non-reconnaissance      Très élevé              Avis juridique et
  réglementaire                                   consultation précoce
                                                  des autorités

  Compromission d'une clé Critique                HSM, Root CA hors
  CA                                              ligne, double contrôle,
                                                  PRA

  Qualification QTSP      Élevé                   CAB dès la conception,
  retardée ou refusée                             analyse d'écart et
                                                  budget de réserve

  Dépendance à un         Élevé                   Architecture
  fournisseur                                     multi-provider et
                                                  contrats de sortie

  Fraude d'identité       Élevé                   Vérification adaptée au
                                                  risque, MFA et
                                                  contrôles anti-fraude

  Perte de preuves        Critique                Archivage immuable,
                                                  sauvegardes et tests de
                                                  restauration

  Transfert international Élevé                   Cartographie des
  non conforme                                    données et analyse
                                                  juridique locale

  Coûts d'exploitation    Élevé                   Déploiement progressif
  excessifs                                       et validation
                                                  commerciale

  Erreur de politique     Élevé                   Revue indépendante et
  cryptographique                                 gestion formelle des
                                                  changements

  Confusion commerciale   Élevé                   Terminologie contrôlée
  sur le niveau de                                et validation juridique
  signature                                       des offres
  -----------------------------------------------------------------------

------------------------------------------------------------------------

## 16. Plan d'action des 90 premiers jours

### Jours 1 à 30 -- Décisions et cadrage

-   [ ] Nommer le sponsor et le responsable du programme.
-   [ ] Définir les cas d'usage prioritaires.
-   [ ] Identifier les documents et secteurs réglementés.
-   [ ] Faire préparer un avis juridique Québec/Canada.
-   [ ] Contacter la Chambre des notaires pour obtenir les exigences
    actuelles.
-   [ ] Sélectionner les juridictions prioritaires.
-   [ ] Définir les objectifs commerciaux et les hypothèses de revenus.
-   [ ] Créer le registre des risques et des décisions d'architecture.

### Jours 31 à 60 -- Architecture et partenaires

-   [ ] Produire les diagrammes C4.
-   [ ] Définir les frontières de sécurité.
-   [ ] Définir les contrats API.
-   [ ] Comparer les fournisseurs CA/TSA/HSM.
-   [ ] Identifier les partenaires d'identification.
-   [ ] Évaluer EJBCA et les autres solutions PKI.
-   [ ] Évaluer DSS et les bibliothèques de signature.
-   [ ] Consulter un CAB européen pour une première analyse
    exploratoire.
-   [ ] Établir le budget détaillé et les besoins de recrutement.

### Jours 61 à 90 -- Validation et lancement

-   [ ] Approuver l'architecture cible.
-   [ ] Lancer le backlog MVP.
-   [ ] Mettre en place le socle CI/CD et DevSecOps.
-   [ ] Créer l'environnement de développement et de test.
-   [ ] Lancer la preuve de concept d'intégration Trust externe.
-   [ ] Lancer la preuve de concept PKI/TSA en laboratoire isolé.
-   [ ] Définir les politiques de sécurité et de conservation.
-   [ ] Établir le plan d'audit et le plan de continuité.
-   [ ] Tenir le premier comité Go/No-Go.

------------------------------------------------------------------------

## 17. Références officielles et techniques à consulter

Les textes, normes, versions, processus d'autorisation et listes de
prestataires évoluent. Vérifier les versions en vigueur avant toute
décision ou soumission.

### Québec et Canada

-   Loi concernant le cadre juridique des technologies de l'information
    : https://www.legisquebec.gouv.qc.ca/fr/document/lc/C-1.1
-   Chambre des notaires du Québec : https://www.cnq.org/
-   Lois et règlements du Québec : https://www.legisquebec.gouv.qc.ca/
-   Commissariat à la protection de la vie privée du Canada :
    https://www.priv.gc.ca/
-   Gouvernement du Canada -- sécurité et identité numérique :
    https://www.canada.ca/

### Union européenne

-   Règlement eIDAS, règlement (UE) no 910/2014 :
    https://eur-lex.europa.eu/eli/reg/2014/910/oj
-   Règlement modificatif eIDAS 2.0, règlement (UE) 2024/1183 :
    https://eur-lex.europa.eu/eli/reg/2024/1183/oj
-   Commission européenne -- Digital Building Blocks / eIDAS :
    https://digital-strategy.ec.europa.eu/
-   Trusted List Browser :
    https://esignature.ec.europa.eu/efda/tl-browser/
-   ENISA : https://www.enisa.europa.eu/

### Normes et spécifications

-   ETSI : https://www.etsi.org/
-   RFC 3161 -- Internet X.509 Public Key Infrastructure Time-Stamp
    Protocol : https://www.rfc-editor.org/rfc/rfc3161
-   RFC 5280 -- Internet X.509 Public Key Infrastructure Certificate and
    CRL Profile : https://www.rfc-editor.org/rfc/rfc5280
-   NIST : https://www.nist.gov/
-   FIPS 140-3 : https://csrc.nist.gov/pubs/fips/140-3/final
-   Digital Signature Services (DSS) :
    https://ec.europa.eu/digital-building-blocks/DSS/webapp-demo/

### Références à compléter lors du cadrage

-   Version courante du cahier des charges de la Chambre des notaires.
-   Liste courante des prestataires autorisés.
-   Exigences et processus du Canadian Federal PKI Bridge.
-   Liste des CAB accrédités pour le périmètre européen retenu.
-   Actes d'exécution eIDAS et versions ETSI applicables à la date de
    l'évaluation.
-   Réglementations locales des pays d'expansion.

------------------------------------------------------------------------

## 18. Conclusion et recommandation

La stratégie recommandée est de construire VinaSign comme une plateforme
ouverte et indépendante, puis d'ajouter progressivement les services de
confiance sous une gouvernance rigoureuse.

**Ordre d'investissement recommandé :**

1.  Commercialiser VinaSign Platform avec des prestataires externes
    reconnus.
2.  Construire le laboratoire VinaSign Trust et démontrer les capacités
    PKI/TSA.
3.  Mettre en place les contrôles, l'exploitation et les audits.
4.  Déterminer les services et juridictions pour lesquels une
    autorisation ou qualification apporte une valeur commerciale réelle.
5.  Engager les démarches officielles, notamment au Québec et dans un
    État membre européen sélectionné.
6.  Étendre l'offre par partenariats et services propriétaires selon les
    reconnaissances effectivement obtenues.

**Décision stratégique :** ne pas investir immédiatement dans une
infrastructure internationale qualifiée complète. Valider d'abord la
demande commerciale, les exigences réglementaires et les coûts réels
avec les autorités, les CAB, les fournisseurs HSM et les partenaires de
certification.

VinaSign doit pouvoir vendre ses services de signature dès la première
phase, tout en construisant les fondations techniques et
organisationnelles qui permettront, si les conditions sont réunies, de
devenir un prestataire de confiance numérique reconnu dans plusieurs
juridictions.
