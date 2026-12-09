# VinaSign — Planning

- **Date** : 22 novembre 2026
- **Hypothèses** :
  - démarrage après le dépôt de la soumission IQ (4 décembre 2026) ;
  - sprints de deux semaines ;
  - vélocité d'environ 36 points par sprint, à recalibrer après le sprint 2 ;
  - réutilisation du moteur du CLM ([VS-ADR-002](../adr/VS-ADR-002-extraction-du-moteur-clm.md)).

## 1. Jalons

| Jalon | Date | Critère de passage |
|---|---|---|
| **J0 — Décisions** | 18 déc. 2026 | ADR VS-001 à 007 et VS-ADR-010 acceptés ; HSM commandés ; auditeur WebTrust présélectionné ; prestataire SMS présélectionné ; équipe nommée ; dépôt `vinasign` créé |
| **J1 — Moteur extrait** | 12 mars 2027 | En intégration, une application de test signe par l'API en mode document (PAdES-B-LTA, pyHanko « VALID ») et en mode empreinte (CMS vérifié par `openssl`) ; clé dans Key Vault |
| **J2 — Prêt à intégrer** | 23 avr. 2027 | SDK Java et TypeScript, iframe et bac à sable publiés au registre privé ; webhooks signés ; OpenAPI figé en v1 |
| **J3 — Décision de pilote** | 21 mai 2027 | Test d'intrusion indépendant sans constat élevé ouvert ; avis juridique reçu ; PRA éprouvé ; EFVP signée ; SAD et Télésoin au vert en préproduction |
| **J4 — Pilote interne en production** | 4 juin 2027 | SAD (notes) et Télésoin (consentements) signent en production pour un groupe pilote |
| **J5 — V1 fonctionnelle** | 30 juil. 2027 | Éditeur tactile, portail autonome, facturation, libre-service, SDK .NET |
| **J6 — Lancement commercial V1** | 30 sept. 2027 | Rapport SOC 2 Type I ; conditions d'utilisation, politique de confidentialité et offre relues par le conseiller juridique ; bascule du CLM pour Lévis faite |
| **V2** | T4 2027 à T2 2028 | Signature avancée, vérification d'identité, apport de clé par le client, instance dédiée, SOC 2 Type II |

## 2. Calendrier des sprints

```mermaid
gantt
    title VinaSign — du cadrage au lancement V1
    dateFormat  YYYY-MM-DD
    axisFormat  %d %b
    section Phase 0
    Cadrage, décisions, autorité, juridique    :p0, 2026-12-07, 2026-12-18
    Congés                                      :crit, 2026-12-21, 2027-01-01
    section Pilote interne
    S1 Fondations                               :s1, 2027-01-04, 14d
    S2 Organisations, applications, caractérisation :s2, after s1, 14d
    S3 Enveloppes et documents                  :s3, after s2, 14d
    S4 HSM, cachet, horodatage, lien, courriel  :s4, after s3, 14d
    S5 Empreinte, vérification, codes, SMS      :s5, after s4, 14d
    S6 Expérience tactile, assertion            :s6, after s5, 14d
    S7 Finalisation, preuve, OpenAPI, webhooks  :s7, after s6, 14d
    S8 SDK, bac à sable, clés d'accès, MCP      :s8, after s7, 14d
    S9 Intégration SAD et Télésoin, intrusion   :s9, after s8, 14d
    S10 Bascule CLM, PRA, pentest, juridique    :s10, after s9, 14d
    S11 Pilote en production                    :milestone, m4, 2027-06-04, 0d
    section V1
    S11-S12 Éditeur tactile, portail            :v1a, 2027-05-25, 28d
    S13-S15 Exploitation SaaS, SDK .NET         :v1b, after v1a, 42d
    Préparation SOC 2 Type I, lancement         :v1c, after v1b, 60d
```

| Sprint | Dates | Stories | Points | Démonstration de fin de sprint |
|---|---|---|---:|---|
| S1 | 4–15 janv. | VS-001 à VS-005 | 34 | Construction verte avec les portes ; RLS prouvée par un test |
| S2 | 18–29 janv. | VS-010 à VS-015, VS-030 | 34 | Une application obtient un jeton `private_key_jwt` ; la suite de caractérisation passe contre le CLM |
| S3 | 1–12 févr. | VS-020 à VS-025 | 29 | Enveloppe créée, PDF déposé et analysé, machine d'états |
| S4 | 15–26 févr. | VS-031, 032, 033, 040, 041, 080 | 34 | PDF scellé PAdES-B-LTA avec une clé Key Vault ; invitation reçue dans Mailpit |
| S5 | 1–12 mars | VS-034, 035, 036, 042, 046, 081, 082 | 36 | **J1** : signature d'empreinte vérifiée par `openssl` ; vérification publique |
| S6 | 15–26 mars | VS-044, VS-050 à VS-055 | 36 | Signature au doigt sur tablette ; session intégrée par assertion ; axe-core au vert |
| S7 | 29 mars–9 avr. | VS-070 à VS-073, 090, 091 | 36 | Dossier de preuve vérifié hors VinaSign ; webhook signé reçu (lundi de Pâques férié) |
| S8 | 12–23 avr. | VS-043, 045, 092 à 095, 110 | 35 | **J2** : SDK publiés ; exemple Spring Boot et React de bout en bout |
| S9 | 26 avr.–7 mai | VS-100, 101, 111, 112 | 29 | SAD et Télésoin signent en intégration ; tests d'intrusion automatisés au vert |
| S10 | 10–21 mai | VS-102, 103, 113, 114, 115 et stabilisation | 24 | **J3** : décision de pilote |
| S11 | 25 mai–4 juin | Mise en production du pilote ; VS-060, 061 | 11 | **J4** : pilote en production |
| S12 | 7–18 juin | VS-062, 063, 064 | 18 | Portail autonome |
| S13 | 21 juin–2 juill. | VS-120, 123, 124 | 13 | Consommation et marque (Fête nationale et fête du Canada fériées) |
| S14 | 5–16 juill. | VS-121, 122 | 16 | Libre-service et paiement hébergé |
| S15 | 19–30 juill. | VS-125 et stabilisation | 5 | **J5** |

La capacité laissée libre en S9 à S15 absorbe le retour du pilote, la dette et la préparation SOC 2. Elle n'est pas du
temps mort.

## 3. Phase 0 — travaux du 7 au 18 décembre 2026

| Travail | Responsable | Livrable |
|---|---|---|
| Valider les ADR VS-001 à 007 | Direction technique | ADR « Accepté » |
| Commander les HSM : deux unités réseau FIPS 140-3 niveau 3 et un HSM hors ligne pour la racine ([VS-ADR-010](../adr/VS-ADR-010-services-de-confiance-operes-par-vina.md) ; plus d'autorité de certification ni d'horodatage tierce) | Architecte et direction | Devis comparés, bon de commande (livraison en 8 à 12 semaines) |
| Présélectionner l'auditeur WebTrust for CAs ; nommer l'architecte sécurité et ICP et les titulaires des rôles séparés | Direction | Lettre de mission ; rôles nommés |
| Choisir le relais courriel et la passerelle SMS | Architecte | Décision et estimation des coûts unitaires |
| Mandater le conseiller juridique (LCCJTI, renseignements de santé, terminologie) | Direction | Mandat signé, échéance au S10 |
| Fixer les objectifs de niveau de service, le RPO et le RTO du pilote avec le SAD et Télésoin | Architecte et produit | Annexe au dossier d'architecture |
| Créer le dépôt `vinasign`, y transférer ces documents et réserver les domaines | Responsable technique | Dépôt initialisé |
| Réserver la capacité de l'équipe `soins-virtuel` pour S9 (intégration) | Direction | Engagement écrit |

## 4. Équipe

| Rôle | Charge | Remarque |
|---|---|---|
| Architecte, responsable technique | 50 % | Garant des ADR, des revues de sécurité et de l'extraction du CLM |
| Développeur·se backend Java (2) | 2 × 100 % | L'un connaît le module CLM, ce qui est un prérequis à VS-030 |
| Développeur·se frontend Angular | 100 % | Interface du signataire, iframe, puis portail |
| QA et automatisation | 50 % | Bacs à sable, e2e, BDD, intrusion |
| DevSecOps | 25 % | Terraform, Key Vault, CI, supervision |
| Architecte sécurité et ICP | 50 % | Piste Confiance : cérémonies, profils, politiques, audits ([§ 7](#7-piste-confiance--sans-tiers)) |
| Développeur·se backend Java, piste Confiance | 100 % | Service `confiance` (VS-E15 à VS-E19) |
| Conseiller·ère juridique, auditeur·rice SOC 2, testeur·se d'intrusion | Externe | Mandats ponctuels |
| **Total interne** | **≈ 4,25 équivalents temps plein** | |

## 5. Budget de cadrage

- **Réalisation jusqu'au pilote (S1 à S11)** :
  - 22 semaines × 4,25 équivalents temps plein ≈ 94 semaines-personnes, soit environ 470 jours-personnes ;
  - à 900–1 200 $ CA par jour-personne, cela fait **≈ 420 000 à 565 000 $ CA**.
- **Réalisation de la V1 (S12 à S15)** :
  - environ 34 semaines-personnes, soit environ 170 jours-personnes ;
  - à 900–1 200 $ CA par jour-personne, cela fait **≈ 155 000 à 205 000 $ CA**.
- **Écart avec le dossier 1** (126 000 à 264 000 $ CA) : il s'explique par ce que ce dossier ne comptait pas.
  - la plateforme de confiance opérée (HSM, clés, autorité partenaire) ;
  - les SDK ;
  - deux intégrations internes ;
  - la bascule du CLM ;
  - les portes de qualité (couverture, mutation, intrusion).
  La réutilisation du CLM est, elle, déjà déduite.
- **Variante réduite** (≈ 7 sprints, ≈ 270 000 à 360 000 $ CA) : mode empreinte et pilote SAD seulement, sans
  expérience tactile ni mode document. Elle valide le moteur et l'intégration, mais ne produit rien de vendable.
- **Coûts externes et récurrents**, à chiffrer en phase 0 :
  - Key Vault Premium, puis Managed HSM ;
  - HSM et infrastructure cryptographique de la piste Confiance, puis audits WebTrust annuels (ordres de grandeur au
    [document stratégique](VinaSign_Roadmap_Implementation_Trust.md), § 11.2) : ils remplacent les certificats de
    cachet et l'horodatage tiers ;
  - SMS et relais courriel ;
  - hébergement Azure pour deux régions ;
  - test d'intrusion indépendant ;
  - avis juridique ;
  - audit SOC 2 ;
  - assurance cyber.

## 6. Risques du planning

| Risque | Probabilité | Impact | Mesure |
|---|---|---|---|
| L'équipe est mobilisée par l'appel d'offres IQ ou le CLM en production (questions d'IQ, attribution) | Élevée | Élevé | Phase 0 après le 4 décembre ; un des deux développeurs backend dédié sans interruption |
| Livraison des HSM ou retard de la piste Confiance au-delà de T2 (4 juin 2027, date de J4) | Moyenne | Élevé (le pilote n'a pas de cachet de production) | Commande en phase 0 ; SoftHSM2 jusqu'à C8 ; décision à J3 : décaler J4 ou ouvrir le pilote sous un fournisseur tiers configuré (VS-157), retiré à T2 |
| Racine Vina non reconnue par Adobe Reader avant l'audit (« validité inconnue ») | Élevée | Moyen | VinaSign Verify, racine déployée chez les organisations pilotes, certificat de réalisation ; voir la [feuille de route Confiance](09-Feuille-de-route-confiance.md), § 7 |
| L'avis juridique impose le mode document ou un niveau plus élevé pour la santé | Moyenne | Moyen | Mode empreinte et niveaux déjà prévus ; l'avis est attendu avant J3 |
| L'équipe `soins-virtuel` n'est pas disponible en S9 | Moyenne | Élevé (pilote décalé) | Capacité réservée en phase 0 ; exemples fournis par le SDK dès J2 |
| Le portage du moteur du CLM révèle un couplage plus fort que prévu | Faible | Moyen | VS-030 en S2 ; ports déjà isolés (`CachetElectronique`, `FournisseurSignature`) |
| IQ refuse la bascule de son CLM | Moyenne | Faible pour VinaSign | IQ reste sur le moteur local ; le retrait est retardé et documenté |
| Vélocité réelle inférieure de 20 % | Moyenne | Moyen | J4 glisse d'un sprint ; le périmètre V1 (E12, E13) absorbe le décalage, jamais les portes de qualité |

## 7. Piste Confiance — sans tiers

Piste parallèle, menée par l'architecte sécurité et ICP et un développeur, à environ 16 points par sprint. Détail des
jalons, du calendrier par sprint (C1 à C14) et des risques : [feuille de route Confiance](09-Feuille-de-route-confiance.md).
Stories : épics VS-E15 à VS-E20 du [backlog](05-Backlog-et-stories.md), 211 points.

| Jalon | Date | Lien avec la piste principale |
|---|---|---|
| **T0 — Décisions** | 18 déc. 2026 | Avec J0 |
| **T1 — Laboratoire** | 26 févr. 2027 | Avant J1 : le moteur extrait signe et horodate avec le service `confiance` (SoftHSM2) ; la démonstration OVH quitte l'ICP OpenSSL |
| **T2 — Indépendance en production** | 4 juin 2027 | Condition de J4 : le pilote signe sans aucun tiers sur le chemin de confiance |
| **T3 — Exploitation auditable** | 30 sept. 2027 | Avec J6 ; aucune promesse « qualifiée » ni « reconnue » |
| **T4 — Reconnaissance** | 2028 | Avec la V2 : audit WebTrust sur une période, puis demande Adobe AATL |
