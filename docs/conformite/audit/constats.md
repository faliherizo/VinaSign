# Registre des constats de préparation à l'audit des services de confiance

| Métadonnée | Valeur |
|---|---|
| Version | 0.1 |
| Statut | Projet |
| Date | 2026-12-06 |
| Propriétaire | Officier de sécurité |
| Tenue à jour | Architecte sécurité et ICP |
| Story | VS-202 (jalon T3) |
| Analyse d'origine | [analyse-ecart-webtrust-etsi.md](analyse-ecart-webtrust-etsi.md) |

**Aucun audit n'a eu lieu.** Ces constats viennent d'une autoévaluation interne ; ils ne remplacent pas ceux d'un
auditeur indépendant, qui seront ajoutés à ce registre sous la même forme.

## 1. Règles du registre

### 1.1 Gravité

| Gravité | Définition | Effet sur l'audit |
|---|---|---|
| **Majeure** | Un contrôle exigé est absent, ou défaillant au point de priver un critère de tout fondement | Bloque l'audit ponctuel. Le critère de T3 exige qu'aucun majeur ne soit ouvert |
| **Mineure** | Le contrôle existe, mais il est incomplet, non fixé dans une politique ou jamais exécuté | Toléré à l'audit ponctuel s'il a une action datée ; doit être clos avant le début de la période d'audit |
| **Observation** | Amélioration ou risque à suivre, sans écart à un critère | Aucun ; revu à chaque revue du registre |

### 1.2 Cycle d'un constat

| Statut | Condition d'entrée |
|---|---|
| Ouvert | Constat inscrit, action et responsable désignés |
| En cours | Travail engagé : story, demande de modification ou procédure en rédaction référencée dans la colonne « Story ou jalon » |
| Clos | Preuve de clôture déposée **et** revue favorable consignée (§ 1.3) |

### 1.3 Clôture

1. Le responsable dépose la preuve attendue (colonne « Preuve de clôture ») :
   - un artefact versionné dans le dépôt (document approuvé avec sa version, essai automatisé vert en CI) ;
   - ou un procès-verbal (cérémonie, exercice, essai), dont l'empreinte SHA-256 est consignée au journal des
     opérations ;
   - ou, pour une pièce hors dépôt (bon de réception, contrat, certificat FIPS), sa référence et son empreinte, sans
     donnée personnelle.
2. L'**officier de sécurité** revoit la preuve et la confronte au critère source. Il ne revoit pas un constat dont il est
   le responsable : un second officier de sécurité ou l'auditeur interne le fait alors.
3. La clôture d'un constat **majeur** est en plus contresignée par l'auditeur interne.
4. La revue est consignée dans l'historique (§ 4) : date, constat, décision, rôle du réviseur.
5. Un constat clos se rouvre si sa preuve cesse de tenir (essai rouge, procédure non suivie, constat d'un auditeur).

### 1.4 Cadence de revue

| Période | Cadence | Participants |
|---|---|---|
| Jusqu'à T3 (30 sept. 2027) | À la fin de chaque sprint de la piste Confiance (toutes les deux semaines) | Officier de sécurité, architecte sécurité et ICP, auditeur interne |
| De T3 à la fin de la période d'audit | Mensuelle | Mêmes rôles, plus la direction chaque trimestre |
| Hors cycle | Après tout incident, exercice, cérémonie ou rapport d'auditeur | Officier de sécurité |
| Revue de clôture avant l'audit ponctuel | Septembre 2027 | Mêmes rôles ; décision écrite de la direction de tenir ou reporter l'audit |

## 2. Synthèse

| Gravité | Ouvert | En cours | Clos | Total |
|---|---:|---:|---:|---:|
| Majeure | 14 | 1 | 0 | 15 |
| Mineure | 17 | 0 | 0 | 17 |
| Observation | 6 | 0 | 0 | 6 |
| **Total** | **37** | **1** | **0** | **38** |

## 3. Constats

| Identifiant | Source (critère) | Gravité | Description | Action corrective | Story ou jalon | Responsable | Échéance | Statut | Preuve de clôture |
|---|---|---|---|---|---|---|---|---|---|
| CONST-001 | WebTrust 4.1, 4.2, 4.8, 4.10, 5.1, 5.2 ; EN 319 401 § 7.5 ; EN 319 421 § 7.6.2 | Majeure | Aucun HSM de production n'est acheté : les clés d'AC, de TSA, d'OCSP et de cachet n'existent que dans SoftHSM2 | Commander deux HSM réseau FIPS 140-3 niveau 3 et un HSM hors ligne ; recevoir sous double contrôle ; initialiser sous quorum ; faire la recette de [hsm-production § 3](../../exploitation/hsm-production.md) | VS-153 ; commande à T0 | Architecte sécurité et ICP | 2027-04-23 | Ouvert | Référence et empreinte du bon de réception ; certificat FIPS 140-3 du modèle ; procès-verbal de recette (`mvn verify` contre la partition de recette, `openssl ts -verify`, `openssl ocsp`) |
| CONST-002 | WebTrust 1.1, 1.2, 4.3, 6.4 ; EN 319 411-1 § 6.1 ; EN 319 421 § 7.7.1 | Majeure | Aucun OID de politique : le PEN IANA n'est pas demandé, `VINASIGN_CONFIANCE_TSA_POLITIQUE` et `VINASIGN_CONFIANCE_AC_POLITIQUE` n'ont pas de valeur de production. Le nom de publication (AIA, CDP, OCSP, TSA) n'est pas réservé | Demander le PEN ; définir l'arc des OID (PC, TSP, profils) ; réserver le nom de publication ; reporter les deux dans les politiques et la configuration de production | Jalon T0 | Architecte sécurité et ICP | 2027-01-29 | Ouvert | Attribution du PEN (référence) ; politiques portant leurs OID ; certificat d'essai émis avec l'OID, pkilint sans erreur |
| CONST-003 | WebTrust 1.1, 1.2, 2.1, 2.2 ; EN 319 401 § 6.1 | Majeure | CP, DPC, PH et DPH sont en version 0.1 « Projet — non en vigueur » ; le comité de gestion des politiques n'est pas constitué ; le contact (DPC § 1.5.2) et la cadence de revue ne sont pas fixés | Constituer le comité ; lever les points « À fixer » ; approuver et publier la version 1.0 par `publier.sh` | VS-200 | Comité de gestion des politiques | 2027-05-21 | Ouvert | Procès-verbal d'approbation du comité ; politiques 1.0 dans le dépôt ; manifeste SHA-256 ; PDF servis par `/politiques/<code>.pdf` |
| CONST-004 | WebTrust 5.4 ; EN 319 401 § 6.2, § 7.1.1, § 7.13 | Majeure | Conditions générales, accord d'abonné, limites de responsabilité, assurance, tarifs et règlement des différends non rédigés ; ressources financières non démontrées ; avis juridique non obtenu | Obtenir l'avis juridique ; rédiger conditions générales et accord d'abonné ; souscrire l'assurance de responsabilité ; compléter PC § 9, PH et DPC § 9 | VS-205 ; jalon T0 | Direction | 2027-05-21 | Ouvert | Avis juridique (référence) ; conditions générales publiées ; attestation d'assurance (référence) |
| CONST-005 | WebTrust 6.8 ; EN 319 411-1 § 6.3.10, § 6.6 | Mineure | L'AIA des certificats émis ne porte que `caIssuers` ; l'URL du répondeur OCSP n'y est pas inscrite (`FabriqueX509`, relevé en VS-200) | Ajouter l'accès `ocsp` à l'AIA, dérivé de l'adresse publique ; mettre à jour DPC § 7.1 | VS-180 (reste) | Architecte sécurité et ICP | 2027-02-26 | Ouvert | Essai automatisé : AIA avec `ocsp` résolu par le service ; pkilint sans erreur ; DPC mise à jour |
| CONST-006 | WebTrust 2.3, 7.1 ; EN 319 421 § 7.6.4 | Mineure | L'AC émettrice du certificat de TSA diffère : « Infrastructure » dans VS-ADR-010 et la DPC § 6.1.1, « Signatures » dans `HierarchieAcTest` et `01-hierarchie-ac.feature` | Trancher (VS-ADR-010 fait foi sauf décision contraire) ; aligner l'essai, le scénario, le script de cérémonie et la DPH § 10 | VS-162 ; cérémonie de production | Architecte sécurité et ICP | 2027-01-29 | Ouvert | Essai et scénario émettant le certificat de TSA par l'AC retenue ; ADR et politiques concordants |
| CONST-007 | WebTrust 3.10, 4.5 ; EN 319 401 § 7.10 ; EN 319 411-1 § 6.4.5 ; EN 319 421 § 7.12 | Majeure | Durée de conservation du journal des opérations, des relevés d'horloge, des journaux chrony, des archives et des sauvegardes de la base `confiance` non fixée (DPC § 5.4.5, § 5.5 ; DPH § 7.7) | Fixer chaque durée d'après l'avis juridique et la durée de preuve des signatures ; la porter dans la configuration et les politiques | VS-205 ; VS-202 | Comité de gestion des politiques | 2027-05-21 | Ouvert | Politiques 1.0 avec les durées ; configuration de production correspondante ; essai de la rétention là où elle est codée |
| CONST-008 | EN 319 421 § 7.7.1 | Mineure | La vérification d'un PDF horodaté par la TSA de service avec pyHanko et la seule racine Vina n'est pas faite (le spike VS-150 l'a montrée sur son propre prototype) | Exécuter la vérification en bac à sable ou en préproduction ; l'automatiser dans la CI ou la porte de déploiement | VS-163 (reste) | Responsable de l'exploitation | 2027-06-04 | Ouvert | Sortie pyHanko « VALID » archivée avec la racine utilisée comme seule ancre ; étape de CI ou procès-verbal |
| CONST-009 | WebTrust 4.7 ; EN 319 401 § 7.9 ; EN 319 421 § 7.13 | Majeure | Le premier exercice de compromission n'est pas tenu ; les objectifs de délai du plan ne sont que proposés | Faire fixer les objectifs par le comité ; tenir l'exercice (scénario « unité TSA ») en recette ; suivre ses constats ici | VS-206 (reste) ; jalon T3 | Officier de sécurité | 2027-06-18 | Ouvert | Procès-verbal selon le gabarit de [plan-compromission § 5](../../exploitation/plan-compromission.md), empreinte au journal ; délais mesurés contre objectifs |
| CONST-010 | WebTrust 3.8 ; EN 319 401 § 7.11 | Mineure | Le premier exercice de restauration de l'archive immuable n'est pas tenu ; les nœuds ne sont pas achetés | Acheter les nœuds ; tenir l'exercice de [archivage-immuable § 4](../../exploitation/archivage-immuable.md) en préproduction | VS-193 (reste) | Responsable de l'exploitation | 2027-06-30 | Ouvert | Registre d'exploitation : échantillon de 200 objets, aucun écart SHA-256, validation hors ligne d'une archive relue |
| CONST-011 | WebTrust 3.4 ; EN 319 401 § 7.6 | Majeure | Contrôles physiques non définis : sites, zones, contrôle et journal d'accès, alimentation, incendie, eau, coffres, destruction des supports | Choisir les sites ; rédiger les exigences physiques ; les intégrer à la déclaration d'applicabilité de `docs/conformite/smsi/` ; vérifier leur mise en place avant l'installation des HSM | VS-201 ; VS-153 | Officier de sécurité | 2027-04-23 | Ouvert | Exigences approuvées ; procès-verbal de visite de chaque site ; journal d'accès en service |
| CONST-012 | WebTrust 3.3 ; EN 319 401 § 7.2 | Majeure | Contrôles du personnel non définis : vérifications préalables, qualification, formation initiale et continue, rotation, sanctions, clauses de confidentialité | Rédiger la procédure ; vérifier et former chaque titulaire avant son habilitation | VS-201 ; jalon T0 | Direction | 2027-03-31 | Ouvert | Procédure approuvée ; registre de formation et de vérification tenu hors dépôt, référencé par rôle |
| CONST-013 | WebTrust 3.3 ; EN 319 401 § 7.1.2 | Majeure | Aucun titulaire de rôle de confiance nommé ; quorum M de N non fixé ; liste des cumuls de rôles interdits non écrite (DPC § 5.2.4) | Nommer les titulaires ; fixer M et N ; écrire la matrice des cumuls interdits ; inscrire les habilitations sous double contrôle | Jalon T0 ; VS-201 | Direction | 2027-01-29 | Ouvert | Décision de nomination (référence) ; matrice des cumuls dans les politiques ; registre `habilitation_operateur` peuplé |
| CONST-014 | WebTrust 3.6, 5.1, 6.1 ; EN 319 401 § 7.4 | Majeure | La MFA des rôles de confiance n'est pas livrée côté plateforme : le service `confiance` s'appuie sur l'identifiant opaque transmis par la plateforme | Livrer la MFA pour les validateurs d'inscription, officiers, opérateurs et auditeurs ; prouver qu'une action sensible sans second facteur est refusée | VS-171 (reste) ; VS-156 | Architecte sécurité et ICP | 2027-04-23 | Ouvert | Essai automatisé et scénario BDD : refus sans MFA ; test d'intrusion sur le parcours |
| CONST-015 | WebTrust 3.1 ; EN 319 401 § 5, § 6.3 | Majeure | Analyse de risques, déclaration d'applicabilité et politique de sécurité de l'information non approuvées | Terminer et faire approuver par la direction les documents de `docs/conformite/smsi/` ; accepter les risques résiduels | VS-201 | Officier de sécurité | 2027-01-29 | En cours | Documents approuvés, version et date ; décision d'acceptation des risques résiduels |
| CONST-016 | WebTrust 4.1, 7.1 ; EN 319 411-1 § 6.5.1 | Majeure | La cérémonie de production de la racine et des AC émettrices n'est pas tenue ; aucune attestation indépendante de la génération des clés n'est prévue | Engager l'auditeur pour attester la cérémonie ; tenir la répétition puis la production ; déposer CRL et certificats | VS-154 ; jalon T2 | Officier de sécurité | 2027-05-07 | Ouvert | Procès-verbaux de répétition et de production (`proces-verbal.txt`, `.p7s`, imprimé signé), empreinte au journal ; rapport d'attestation de l'auditeur |
| CONST-017 | WebTrust 6.1, 6.3 ; EN 319 411-1 § 6.2.2 | Majeure | Pièces justificatives de l'identité d'une organisation, liste de contrôle de l'opérateur, délai de traitement et règle de nouvelle vérification au changement de clé non fixés | Fixer les pièces (registre des entreprises, mandat), la liste de contrôle et le délai ; les porter dans la PC, la DPC et l'écran d'approbation | VS-172 ; VS-171 ; VS-205 | Comité de gestion des politiques | 2027-04-23 | Ouvert | Politiques mises à jour ; scénario BDD : une demande sans pièce exigée est refusée |
| CONST-018 | WebTrust 3.8, 4.2 ; EN 319 401 § 7.11 | Majeure | Aucun essai de continuité tenu : bascule de site, restauration d'une sauvegarde HSM sous quorum, sauvegarde et restauration de la base `confiance`, PRA | Fixer la sauvegarde de la base `confiance` ; tenir un premier essai de chaque procédure avant la mise en production | VS-153 ; VS-164 ; jalon T2 | Responsable de l'exploitation | 2027-06-04 | Ouvert | Registre d'exploitation : essai de bascule ([hsm-production § 5](../../exploitation/hsm-production.md)), restauration HSM sur recette, restauration de base, durées mesurées |
| CONST-019 | WebTrust 3.8 (cessation) ; EN 319 401 § 7.12 ; EN 319 421 § 7.14 | Majeure | Aucun plan de cessation : préavis, entité gardienne des archives et du journal, destruction des clés, révocations finales | Rédiger et faire approuver le plan ; prévoir son financement | VS-200 ; VS-205 ; jalon T3 | Direction | 2027-09-17 | Ouvert | Plan approuvé ; DPC § 5.8 et DPH § 7.10 complétées |
| CONST-020 | WebTrust 3.6, 3.10 ; EN 319 401 § 7.4 | Mineure | Le rôle applicatif de la base `confiance` n'est pas encore privé de `UPDATE` et `DELETE` au provisionnement ; seul le déclencheur protège le journal | Créer le rôle restreint au provisionnement ; prouver le refus par un essai sur la base provisionnée | VS-155 (reste) ; jalon T1 | Responsable de l'exploitation | 2027-02-26 | Ouvert | Essai d'intégration : `UPDATE` et `DELETE` refusés au rôle applicatif ; script de provisionnement versionné |
| CONST-021 | WebTrust 3.10 ; EN 319 401 § 7.10 | Mineure | Le journal des opérations n'est pas ancré par un jeton de VinaSign Time | Ancrer périodiquement la tête de chaîne par un jeton ; vérifier l'ancre à l'export | VS-155 (reste) | Architecte sécurité et ICP | 2027-06-04 | Ouvert | Essai automatisé : ancre vérifiée par `openssl ts -verify` ; scénario BDD |
| CONST-022 | WebTrust 3.9, 3.10 | Mineure | Aucune revue périodique du journal ni des habilitations par l'auditeur interne n'est fixée | Fixer la fréquence (au moins mensuelle) et le mode opératoire ; tenir une première revue | VS-201 | Auditeur interne | 2027-03-31 | Ouvert | Procédure approuvée ; compte rendu de la première revue |
| CONST-023 | WebTrust 4.11 | Mineure | Calendrier de changement de clé des AC et de la racine non fixé ; procédure de renouvellement des délégués OCSP (`P90D`) non écrite | Écrire le calendrier et la procédure ; outiller le renouvellement des délégués | VS-154 ; VS-180 | Officier de sécurité | 2027-05-07 | Ouvert | DPC § 5.6 complétée ; essai ou scénario de renouvellement d'un délégué |
| CONST-024 | WebTrust 4.5, 4.6 ; EN 319 421 § 7.6.7 | Mineure | Ni l'archivage ni la destruction des clés d'AC et de TSU en fin de vie ne sont décrits | Écrire la procédure (double contrôle, procès-verbal, attestation du fabricant) | VS-153 ; VS-206 | Officier de sécurité | 2027-05-07 | Ouvert | Procédure approuvée ; DPC § 6.2.10 et DPH § 10 complétées |
| CONST-025 | WebTrust 6.6, 6.7 ; EN 319 411-1 § 6.3.9 | Mineure | Parcours de demande de révocation par l'abonné, délai de décision et durée maximale de suspension non fixés ; le service n'impose aucune limite | Fixer les délais et la durée ; faire lever ou convertir une suspension échue ; ouvrir le parcours dans le portail | VS-174 ; VS-171 | Comité de gestion des politiques | 2027-05-21 | Ouvert | Politiques mises à jour ; essai : suspension échue traitée selon la règle |
| CONST-026 | WebTrust 6.8 | Mineure | Cadences de production des CRL (`periode`, `validite`) non fixées ; en-têtes de cache des réponses OCSP GET (RFC 5019) absents | Fixer les cadences par AC ; ajouter `Cache-Control` aux réponses GET | VS-181 ; VS-180 | Architecte sécurité et ICP | 2027-02-26 | Ouvert | Configuration de production ; DPC § 4.9.7 et § 7.3 ; essai des en-têtes |
| CONST-027 | WebTrust 3.5, 6.8 ; EN 319 401 § 7.7 | Mineure | Objectif de disponibilité des services de statut non fixé dans la DPC ; porte `perf/horodatage.sh` jamais exécutée sur la préproduction à deux sites ; disponibilité 99,9 % de `perf/SLI-SLO-SLA.md` non mesurée | Fixer l'objectif ; exécuter la porte ; publier la mesure de supervision | VS-164 ; VS-182 | Responsable de l'exploitation | 2027-06-04 | Ouvert | Rapport de la porte (P95, P99, erreurs) ; tableau de disponibilité d'un mois |
| CONST-028 | WebTrust 3.9 ; EN 319 401 § 7.8 | Mineure | Les tests d'intrusion (`securite/`, ZAP) ne visent que la plateforme ; le service `confiance` n'a aucune analyse dynamique ni test d'intrusion | Étendre la campagne aux deux connecteurs du service ; prévoir un test d'intrusion indépendant avant T3 | VS-202 ; jalon T2 | Officier de sécurité | 2027-06-04 | Ouvert | Rapport de campagne sans vulnérabilité haute ou critique ouverte |
| CONST-029 | WebTrust 3.2, 4.8 ; EN 319 401 § 7.3 | Mineure | Aucun inventaire des actifs (HSM, partitions, cartes du quorum, sauvegardes, supports, hôtes) ; manipulation et destruction des supports non définies | Tenir l'inventaire dans le SMSI dès la réception des HSM ; écrire la procédure des supports | VS-201 ; VS-153 | Officier de sécurité | 2027-04-23 | Ouvert | Inventaire à jour (référence) ; procédure approuvée |
| CONST-030 | WebTrust 3.5 ; EN 319 401 § 7.7, § 7.9 | Mineure | Hors compromission de clé, aucune procédure générale d'incident (qualification, délais de notification aux abonnés et parties utilisatrices) ni de traitement des vulnérabilités (délai de correction) | Rédiger la procédure ; la relier aux alertes existantes (horloge, sondes, journal) | VS-201 | Officier de sécurité | 2027-06-18 | Ouvert | Procédure approuvée ; un incident simulé traité de bout en bout |
| CONST-031 | WebTrust 3.7 ; EN 319 401 § 7.7 | Mineure | Les portes de qualité encadrent le code, mais l'approbation et la traçabilité d'un changement de production (configuration, image, profil) ne sont pas écrites | Écrire le processus (demande, double approbation des changements sensibles, consignation `configuration-modifiee`) | VS-201 ; jalon T2 | Responsable de l'exploitation | 2027-06-04 | Ouvert | Processus approuvé ; trace d'un changement réel de bout en bout |
| CONST-032 | WebTrust 6.4 ; EN 319 411-1 § 6.6 | Mineure | Profils des cachets selon EN 319 412-3 (`organizationIdentifier`, QCStatements le cas échéant) non fixés | Fixer le profil ; ajouter `lint_etsi_cert` aux essais | VS-171 | Architecte sécurité et ICP | 2027-06-04 | Ouvert | Essai : cachet émis passant pkilint ETSI sans erreur |
| CONST-033 | EN 319 421 § 7.7.2 | Observation | La traçabilité à UTC repose sur trois sources NTS d'opérateurs indépendants ; UTC(NRC) n'est qu'une source de contrôle tant que le CNRC ne sert pas NTS | Documenter la chaîne de traçabilité de chaque source ; réévaluer à T0 ; étudier un récepteur GNSS par site | Jalon T0 ; VS-161 | Responsable de l'exploitation | 2027-06-04 | Ouvert | Note de traçabilité jointe à la DPH |
| CONST-034 | EN 319 401 § 7.10 ; EN 319 421 § 7.12 | Observation | Les jetons émis ne sont ni consignés ni conservés par le service | Décider s'il faut un registre (numéro de série, instant, unité) et sa durée | VS-202 ; VS-205 | Comité de gestion des politiques | 2027-05-21 | Ouvert | Décision consignée dans la DPH |
| CONST-035 | WebTrust 3.8, 3.9 | Observation | Le « registre d'exploitation » cité par plusieurs procédures (bascule, restauration, sauvegardes) n'a ni forme ni emplacement définis | Définir le registre, son accès et sa conservation | VS-201 | Responsable de l'exploitation | 2027-02-26 | Ouvert | Registre en service, référencé par les procédures |
| CONST-036 | WebTrust 1, 2.1 | Observation | VS-ADR-010 est au statut « Proposé » ; aucun auditeur WebTrust n'est présélectionné | Faire accepter l'ADR et présélectionner l'auditeur à T0 ; signer la lettre de mission avant la cérémonie de production | Jalon T0 ; VS-203 | Direction | 2026-12-18 | Ouvert | ADR au statut « Accepté » ; lettre de mission (référence) |
| CONST-037 | EN 319 421 § 7.6.2 | Observation | Algorithme et taille de la clé de la première TSU de production non fixés | Fixer avant la cérémonie de génération de la TSU | VS-162 | Architecte sécurité et ICP | 2027-05-07 | Ouvert | DPH § 5.1 complétée |
| CONST-038 | EN 319 401 § 7.14 | Observation | Les fournisseurs de HSM, de stockage objet et de sources de temps ne sont pas évalués | Évaluer chaque fournisseur (sécurité, continuité, support) dans le SMSI | VS-201 ; VS-153 | Officier de sécurité | 2027-06-18 | Ouvert | Évaluations jointes au SMSI |

## 4. Historique

| Version | Date | Statut | Changement |
|---|---|---|---|
| 0.1 | 2026-12-06 | Projet | Ouverture du registre : 38 constats issus de l'analyse d'écart 0.1 (15 majeurs, 17 mineurs, 6 observations) |
