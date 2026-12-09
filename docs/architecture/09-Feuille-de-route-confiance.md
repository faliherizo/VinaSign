# VinaSign — Feuille de route Confiance : horodatage, certificats et statut sans tiers

- **Date** : 5 décembre 2026
- **Statut** : proposé, à décider au jalon T0 (18 décembre 2026)
- **Objectif** : VinaSign ne dépend d'aucun tiers pour l'horodatage, l'émission et le statut des certificats, la
  protection des clés ni la validation des preuves.
- **Décision d'architecture** : [VS-ADR-010](../adr/VS-ADR-010-services-de-confiance-operes-par-vina.md)
- **Source analysée** : [VinaSign_Roadmap_Implementation_Trust.md](VinaSign_Roadmap_Implementation_Trust.md)
  (document stratégique sur 48 mois)
- **Stories** : épics VS-E15 à VS-E20 du [backlog](05-Backlog-et-stories.md)
- **Maquettes** : [écrans de la piste Confiance](../maquettes/confiance/README.md) (console d'exploitation, portail,
  pages publiques)

## 1. En bref

1. **L'indépendance technique est atteignable en six mois** (jalon T2, 4 juin 2027). L'essentiel du moteur existe :
   - PAdES-B-LTA ;
   - repli entre autorités d'horodatage ;
   - renouvellement des archives (VS-132) ;
   - vérification publique ;
   - données de validation (DSS) ;
   - port `CleDeSignature`.

   Il manque l'exploitation de production :
   - clés dans des HSM propres ;
   - temps traçable ;
   - hiérarchie d'AC avec racine hors ligne ;
   - OCSP et CRL robustes ;
   - double contrôle et audit.
2. **La reconnaissance par des tiers prend plus longtemps** (jalon T4, 2028). Elle passe par l'audit WebTrust sur
   une période, puis l'inscription à Adobe AATL. D'ici là, Adobe Reader affiche « validité inconnue » chez un
   destinataire qui n'a pas importé la racine Vina. VinaSign Verify et la diffusion de la racine compensent, sans
   l'effacer : c'est le risque principal (§ 7).
3. **Pas de cryptographie maison** : un service `confiance` sur Bouncy Castle et PKCS#11, sous nos portes de qualité.
   EJBCA et SignServer restent l'alternative, tranchée par le spike VS-150.
4. **Aucune promesse prématurée** : jamais « qualifié » ni « reconnu » avant une décision formelle.

## 2. Analyse du document stratégique

### 2.1 Retenu tel quel

| Principe du document | Traduction dans VinaSign |
|---|---|
| Séparation Platform / Trust (ADR-001) | Service `confiance` séparé, schéma et réseau propres, appelé en mTLS (VS-151) |
| Pas de cryptographie maison (ADR-002) | Bouncy Castle et PKCS#11 ; vérification croisée `openssl`, pyHanko, linter de certificats |
| Clés en HSM, racine hors ligne (ADR-003, ADR-004) | HSM réseau propres, racine hors ligne, cérémonies outillées (VS-152 à VS-154) |
| Multi-fournisseur, multi-juridiction (ADR-005, ADR-006) | Référentiel `fournisseur-confiance` par organisation et juridiction (VS-157) |
| Validation non visuelle (ADR-009) | Liste de confiance VinaSign, validation selon ETSI EN 319 102-1 (VS-190, VS-192) |
| Pas de communication avant qualification (ADR-010) | Critère de sortie de T3 ; avis juridique (VS-205) |
| Documents CP, CPS, TSP, TSPS, plan de compromission (§ 7.3) | VS-200, VS-206 |
| Jalons Go / No-Go (§ 13) | Jalons T0 à T4 ci-dessous, avec critères vérifiables |

### 2.2 Adapté à l'objectif « sans tiers »

| Point du document | Adaptation | Pourquoi |
|---|---|---|
| Ordre d'investissement : prestataires externes d'abord, CA et TSA en laboratoire aux mois 6 à 15, production au mois 24 | Laboratoire au mois 3 (T1), production au mois 6 (T2) | L'objectif de la direction ; une grande partie de la technique existe déjà |
| EJBCA « ou autre solution éprouvée » | Service propre sur Bouncy Castle, EJBCA en alternative (spike VS-150) | Couverture par classe, mutation et tests de contrat ; empreinte mémoire compatible avec le VPS ; protocoles bornés |
| DSS comme composant de signature | Moteur PAdES existant conservé ; DSS en oracle de test de la validation (VS-192) | Le moteur est déjà validé par pyHanko et veraPDF |
| Azure Blob ou équivalent | Stockage objet auto-hébergé avec verrou WORM (VS-193) | Azure est un tiers |
| `jurisdictionCode`, `trustProviderId`, etc. en champs libres | Référentiels en base (règle « tout est dynamique ») | Aucune liste figée dans le code |

### 2.3 Lacunes du document, comblées ici

- **Source de temps** : une seule ligne dans le document (US-039). Une TSA exige :
  - un temps traçable à UTC, avec une exactitude déclarée ;
  - le refus d'émettre hors tolérance ;
  - des preuves de synchronisation conservées.

  Voir VS-161.
- **Unicité des numéros de série** entre deux instances de la TSA, et **période d'usage de la clé** plus courte que la
  validité du certificat (VS-162, VS-164).
- **Diffusion des ancres de confiance** : le document ne dit pas comment un destinataire fait confiance à la racine
  avant l'audit (VS-175, VS-190, VS-191, § 7).
- **Certificat OCSP délégué**, avec `id-pkix-ocsp-nocheck`, et réponse « inconnu » plutôt que « bon » pour un numéro
  inconnu (VS-180).
- **Agilité cryptographique** : des profils et algorithmes configurables, pour la migration post-quantique
  (ML-DSA) à venir (VS-170).
- **Portes de qualité** : le document cite des tests, pas les seuils. Ici, la définition de « terminé » du backlog
  s'applique à chaque story.

### 2.4 Écarté pour cette feuille de route

- **Qualification eIDAS (QTSP)** : elle exige un établissement dans un État membre. C'est la phase 4 du document,
  hors de l'objectif d'indépendance ; à réévaluer après T4.
- **Prestataire autorisé de la Chambre des notaires** : la signature notariale reste hors périmètre, sauf décision
  explicite après l'avis juridique (VS-205).
- **VinaSign ID en propre** (vérification de pièce et de visage) : le port `FournisseurIdentite` (VS-131) suffit.
  Construire la vérification elle-même est un autre produit (§ 3).

## 3. Dépendances à des tiers : aujourd'hui et cible

| Service | Aujourd'hui | Cible | Story |
|---|---|---|---|
| Horodatage RFC 3161 | TSA externe prévue en production (VS-ADR-003) ; OpenSSL `ts` en démonstration | **VinaSign Time**, deux sites, chacun repli de l'autre | VS-160 à VS-165 |
| Cachet d'organisation | AC partenaire prévue ; PKCS#12 de démonstration | **AC émettrice Vina**, clé en HSM | VS-170, VS-171 |
| Certificat individuel (signature avancée) | AC partenaire prévue (VS-130) | **AC émettrice Vina**, après identité vérifiée | VS-172, VS-173 |
| OCSP et CRL | `serveur.py` (OpenSSL) en démonstration | **Répondeur et CRL Vina**, haute disponibilité | VS-180 à VS-182 |
| Protection des clés | Azure Key Vault (production prévue), PKCS#12 (poste) | **HSM propriété de Vina** (PKCS#11), SoftHSM2 en CI | VS-152, VS-153 |
| Validation | `VerificateurPades` (magasin d'ancres implicite) | **Liste de confiance VinaSign** et **VinaSign Verify** public | VS-190 à VS-192 |
| Conservation immuable | Azure Blob (production prévue), Azurite (démonstration) | **Stockage objet propre, verrou WORM**, deux sites | VS-193 |
| Temps | Horloge de l'hôte | **chrony et NTS**, trois sources UTC dont UTC(NRC) ; GNSS plus tard | VS-161 |
| Vérification d'identité | Port générique (VS-131) | Inchangé : fournisseur choisi par configuration | — |
| SMS, relais courriel, paiement | Prestataires (passerelle SMS, relais, Stripe) | Inchangé : hors de la chaîne de confiance cryptographique | — |

Le **temps UTC** et le **matériel HSM** restent extérieurs par nature. Le premier est une référence de traçabilité
nationale, le second un produit acheté et opéré par Vina. Aucun des deux n'est un service tiers sur le chemin de
signature.

## 4. Architecture cible

```text
Plateforme VinaSign (serveur existant)
  signature ── port CleDeSignature ──► PKCS#11 ──► HSM Vina (partition « cachets »)
  signature ── AutoritesHorodatage ──► VinaSign Time (site A), puis site B en repli
  verification ── liste de confiance VinaSign (versionnée)
        │  mTLS, réseau interne
        ▼
Service « confiance » (nouveau déployable, schéma propre)
  AC émettrice « Signatures » ─┐
  AC émettrice « Infrastructure » ─┼─► HSM Vina (partitions séparées, quorum M de N)
  TSA (RFC 3161, EN 319 422) ──┘      chrony + NTS : ≥ 3 sources UTC, écart surveillé
  Autorité d'enregistrement (opérateur distinct), journal d'audit chaîné et ancré
  Publication : POST /tsa, POST /ocsp, GET /crl/*.crl, GET /ac/*.cer, GET /politiques/*
        ▲
Racine hors ligne (HSM hors ligne, coffre) : cérémonies seulement (AC subordonnées, CRL racine semestrielle)
```

## 5. Jalons

| Jalon | Date | Critère de passage (vérifiable) |
|---|---|---|
| **T0 — Décisions** | 18 déc. 2026 | VS-ADR-010 accepté ; HSM commandés (délai de livraison de 8 à 12 semaines) ; auditeur WebTrust présélectionné ; conseiller juridique mandaté (VS-205) |
| **T1 — Laboratoire** | 26 févr. 2027 | Service `confiance` sur SoftHSM2 : jetons vérifiés par `openssl ts -verify` et pyHanko ; certificats sans erreur au linter ; OCSP et CRL servis ; la démonstration OVH n'utilise plus l'ICP OpenSSL |
| **T2 — Indépendance en production** | 4 juin 2027 | HSM en service sur deux sites ; cérémonie de la racine faite et journalisée ; TSA refusant hors tolérance ; cachets émis par l'AC Vina ; **un test d'intégration prouve qu'aucun hôte tiers n'est appelé** sur le chemin de signature, d'horodatage et de statut |
| **T3 — Exploitation auditable** | 30 sept. 2027 | CP, CPS, TSP et TSPS publiées ; SMSI du périmètre ; exercice de compromission réussi ; audit de préparation sans constat majeur ouvert |
| **T4 — Reconnaissance** | 2028 | Audit WebTrust ponctuel (T4 2027), puis sur une période d'au moins six mois ; demande Adobe AATL déposée ; décision de l'éditeur. Aucune annonce de reconnaissance avant cette décision |

## 6. Calendrier de la piste Confiance

Hypothèse : une piste parallèle au [planning](06-Planning.md), menée par l'architecte sécurité et ICP et un
développeur, soit environ 16 points par sprint de deux semaines. Les sprints reprennent le calendrier S1 à S15.

| Sprint | Stories | Points | Démonstration |
|---|---|---:|---|
| C1 (S1) | VS-150, VS-151, VS-205 | 16 | Spike tranché ; service `confiance` démarré en mTLS ; avis juridique commandé |
| C2 (S2) | VS-152, VS-155 | 13 | Cachet signé par PKCS#11 (SoftHSM2) ; journal d'audit chaîné |
| C3 (S3) | VS-160, VS-170 | 16 | Hiérarchie de laboratoire ; premier jeton Vina vérifié par pyHanko |
| C4 (S4) | VS-180, VS-181, VS-175, VS-190 | 19 | **T1** : OCSP, CRL, publication ; vérification contre la seule liste Vina |
| C5 (S5) | VS-161, VS-162, VS-154 | 18 | TSA refusant hors tolérance ; répétition à blanc de la cérémonie |
| C6 (S6) | VS-171, VS-172 | 16 | Cachet d'une organisation émis à sa vérification, approuvé par un opérateur distinct |
| C7 (S7) | VS-156, VS-174, VS-157 | 15 | Révocation sous double contrôle ; fournisseur de confiance choisi par organisation |
| C8 (S8) | VS-153, VS-164, VS-182 | 16 | HSM de production installés ; deux sites de TSA ; sondes de statut |
| C9 (S9) | VS-163, VS-193, VS-194 | 14 | Cérémonie de production ; plateforme basculée ; archive WORM propre |
| C10 (S10) | VS-200, VS-206 | 13 | Politiques publiées ; exercice de compromission |
| C11 (S11) | Mise en production, VS-191 | 8 | **T2** ; VinaSign Verify public |
| C12 (S12) | VS-192, VS-201 | 13 | Validation conforme aux cas ETSI retenus ; SMSI |
| C13 (S13) | VS-173 | 13 | Signature avancée avec certificat individuel Vina |
| C14 (S14) | VS-165, VS-202 | 13 | Horodatage offert aux tiers ; audit de préparation |
| — | VS-203, VS-204 | 8 | **T3**, puis **T4** (2028), au rythme des auditeurs et d'Adobe |

Total : 211 points, environ 14 sprints de piste. Le chemin critique n'est pas le développement : c'est la livraison
des HSM (T0 vers C8) et la durée de la période d'audit (T3 vers T4).

## 7. Risques

| Risque | Niveau | Mesure |
|---|---|---|
| Racine Vina non reconnue par Adobe avant T4 (« validité inconnue ») | Élevé | VinaSign Verify public (VS-191) ; racine et empreintes publiées (VS-175) ; déploiement de la racine chez les organisations clientes, par stratégie de groupe ou réglages Adobe ; certificat de réalisation ; adaptateur tiers configurable pour un client qui exige une reconnaissance immédiate (VS-157) |
| Compromission d'une clé d'AC ou de TSA | Critique | HSM, racine hors ligne, double contrôle, plan de compromission exercé (VS-153, VS-156, VS-206) |
| Dérive d'horloge, jetons faux | Élevé | Refus hors tolérance, trois sources NTS, alerte, preuves de synchronisation conservées (VS-161) |
| Délai de livraison des HSM | Moyen | Commande à T0 ; SoftHSM2 jusqu'à C8 ; même interface PKCS#11 |
| Erreur de profil de certificat | Élevé | Linter sans erreur en CI ; revue indépendante avant la cérémonie de production |
| Moteur propre plus coûteux que prévu | Moyen | Spike VS-150 avec critère d'échange vers EJBCA et SignServer |
| Confusion commerciale sur le niveau | Élevé | Terminologie validée (VS-205) ; critère de T3 |

## 8. Décisions attendues à T0

- [ ] Accepter [VS-ADR-010](../adr/VS-ADR-010-services-de-confiance-operes-par-vina.md).
- [ ] Commander les HSM : deux unités réseau FIPS 140-3 niveau 3 et un HSM hors ligne pour la racine, sur devis
  comparés.
- [ ] Nommer l'architecte sécurité et ICP, et les titulaires des rôles séparés (officier de sécurité, opérateurs,
  auditeur interne).
- [ ] Présélectionner un auditeur WebTrust for CAs.
- [ ] Mandater le conseiller juridique (VS-205).
- [ ] Demander un numéro d'entreprise privé à l'IANA (PEN) : arc des OID de politique de l'ICP et de la TSA. Les arcs
  `2.25` et `2.999` sont refusés par les linters ([spike VS-150](../../spikes/vs-150-moteur-icp/README.md), § 3).
- [ ] Réserver le nom de publication de l'ICP (par exemple `confiance.vinasign…`) : AIA, CDP, OCSP et TSA
  l'inscrivent dans des certificats valides vingt ans, il ne pourra plus changer.
- [ ] Retirer de la phase 0 du [planning](06-Planning.md) la présélection d'une autorité de certification et
  d'autorités d'horodatage externes.
