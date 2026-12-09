# Spike VS-150 — moteur de l'ICP : Bouncy Castle et PKCS#11, ou EJBCA et SignServer

- **Date** : 5 décembre 2026
- **Décision éclairée** : [VS-ADR-010](../../docs/adr/VS-ADR-010-services-de-confiance-operes-par-vina.md), option 3
  (service `confiance` sur Bouncy Castle et PKCS#11), sous réserve de ce spike
- **Verdict** : **option 3 confirmée**. Les trois critères de l'ADR sont satisfaits (§ 2).
- **Nature** : prototype jetable, volontairement hors des portes de qualité du serveur (couverture, mutation,
  ArchUnit). Rien de ce dossier n'est repris tel quel : VS-151, VS-152, VS-160, VS-170 et VS-180 réécrivent ces
  mécanismes dans le service `confiance`, sous tests, avec les enseignements du § 3.

## 1. Ce qui a été construit et éprouvé

Une ICP d'essai complète, dans un conteneur limité à 2 processeurs et 1 Go :

- **Clés** : SoftHSM2 par PKCS#11 (SunPKCS11). Toutes les clés d'autorité sont générées dans le jeton avec
  `CKA_SENSITIVE`, `CKA_EXTRACTABLE=false` et `CKA_TOKEN`, fixés par la configuration du module, pas par le code.
- **Hiérarchie** :
  - racine (ECDSA P-384) ;
  - AC « Signatures » et AC « Infrastructure » (P-256, `pathLen=0`) ;
  - TSA ;
  - deux délégués OCSP ;
  - un cachet d'organisation ;
  - un certificat révoqué.
- **Horodatage** RFC 3161 :
  - SHA-2 seulement ;
  - ESSCertIDv2 ;
  - nonce et `certReq` ;
  - précision déclarée ;
  - numéros de série aléatoires de 127 bits ;
  - refus `timeNotAvailable` quand l'écart d'horloge dépasse 100 ms.
- **Statut** :
  - répondeur OCSP RFC 6960 signé par délégué (`id-pkix-ocsp-nocheck`), « inconnu » pour un numéro jamais émis ;
  - CRL avec `cRLNumber` et AKI ;
  - publication par AIA et CDP.

Environ 700 lignes de Java ([src/](src/main/java/ca/vinaitsolution/vinasign/spike/icp)), vérifiées par des outils
qui n'en dépendent pas ([verifier.sh](verifier.sh)) :

| # | Contrôle | Outil | Résultat |
|---|---|---|---|
| 1 | Aucune clé d'autorité exportable (`getEncoded()` nul) ; 7 clés « never extractable » dans le jeton | Java, `pkcs11-tool` | OK |
| 2 | Jeton valide jusqu'à la racine ; politique, nonce, précision ; EKU `timeStamping` critique | `openssl ts -verify` (OpenSSL 3) | OK |
| 3 | SHA-1 refusé (`badAlg`) ; écart de 150 ms refusé (`timeNotAvailable`) ; mauvais type de contenu : 415 | OpenSSL, curl | OK |
| 4 | OCSP : `good` pour la TSA, `revoked (keyCompromise)` pour le révoqué, `unknown` pour un numéro jamais émis ; signature du délégué vérifiée | `openssl ocsp` | OK |
| 5 | Trois CRL signées ; le révoqué y figure | `openssl crl` | OK |
| 6 | Sept certificats, une CRL, une réponse OCSP sans erreur RFC 5280 | pkilint | OK |
| 7 | PDF PAdES signé par le cachet, **horodaté par la TSA Vina**, jugé VALID avec la **seule racine Vina** comme ancre | pyHanko 0.25.1 | OK |
| 8 | Charge (ci-dessous) | client Java | OK |

**26 contrôles sur 26 réussis.**

### Mesures (2 processeurs, SoftHSM2)

| Mesure | Requêtes | Erreurs | Débit | p50 | p95 | p99 | Séries uniques |
|---|---:|---:|---:|---:|---:|---:|---|
| Saturation, 32 en parallèle | 5 000 | 0 | 397 /s | 89 ms | 177 ms | 195 ms | oui |
| Débit imposé, 50 /s pendant 20 s (critère VS-164) | 1 000 | 0 | 50 /s | 2,0 ms | 3,0 ms | 3,8 ms | oui |

| Empreinte | Service `confiance` (spike) | SignServer CE (image officielle, mesurée à vide, mêmes limites de 2 processeurs) |
|---|---|---|
| Démarrage (spike : hiérarchie générée comprise) | 0,7 s | 67 s jusqu'au contrôle de santé |
| Mémoire au repos / après charge | 87 Mo / 115 Mo | 635 Mio au repos, sans worker ni base externe |
| Image | JRE 21 et un jar de 8,6 Mo (l'image du spike, 413 Mo, embarque aussi les outils de vérification Python) | 705 Mo (`keyfactor/signserver-ce`), à quoi s'ajoute EJBCA CE pour l'AC |

Le débit de saturation est borné par SoftHSM2, logiciel, sur deux processeurs. Un HSM réseau signe ECDSA P-256 à
plusieurs milliers d'opérations par seconde : le besoin estimé de VinaSign est de quelques jetons par seconde.

## 2. Critères de VS-ADR-010

| Critère | Seuil | Mesuré | Verdict |
|---|---|---|---|
| 1. Conformité vérifiée par des outils indépendants | `openssl`, pyHanko, un linter : aucun échec | 26 sur 26 (§ 1) | **Satisfait** |
| 2. p95 de la TSA | < 300 ms | 3,0 ms à 50 /s ; 177 ms à saturation | **Satisfait** |
| 3. Estimation | ≤ 1,5 × celle d'EJBCA et SignServer | ≈ 1,0 × (ci-dessous) | **Satisfait** |

**Estimation comparée** des stories qui dépendent du moteur :

| Story | Bouncy Castle | EJBCA et SignServer | Remarque |
|---|---:|---:|---|
| VS-160 TSA | 8 | 3 | Configuration d'un worker SignServer |
| VS-162 Certificat de TSA, renouvellement | 5 | 3 | |
| VS-164 Deux sites, haute disponibilité | 5 | 8 | SignServer en grappe : base partagée et WildFly |
| VS-170 Hiérarchie, profils | 8 | 5 | Profils EJBCA par l'interface d'administration |
| VS-171 Cachet à la vérification | 8 | 8 | Appel REST d'EJBCA depuis la plateforme |
| VS-172 Autorité d'enregistrement | 8 | 5 | Interface RA d'EJBCA, à intégrer au double contrôle |
| VS-174 Révocation | 5 | 3 | |
| VS-180, VS-181, VS-182 OCSP, CRL, supervision | 14 | 7 | |
| Déployer, mettre à jour et durcir deux produits Jakarta EE sur deux sites | — | 8 | Images, correctifs, Trivy |
| Client mTLS, adaptation des erreurs, tests de contrat contre un produit externe | — | 5 | |
| Audit propre (VS-155) relié aux journaux de deux produits | — | 5 | Corrélation de journaux tiers |
| **Total** | **61** | **60** | **≈ 1,0** |

Le seul gain d'EJBCA porte sur la configuration initiale. Il est absorbé par l'exploitation de deux serveurs
d'application de plus, qui échappent à nos portes de qualité : couverture, mutation, tests de contrat, ArchUnit. Le
service propre garde l'orchestration, les politiques et l'audit dans un code que nous testons. La cryptographie
reste celle de Bouncy Castle.

## 3. Enseignements pour les stories suivantes

1. **OID de politique : demander un numéro d'entreprise IANA (PEN) à T0.** C'est gratuit, en quelques semaines.
   Deux essais ont échoué au linter :
   - `2.25.<UUID>` : arc de plus de 32 bits ;
   - `2.999.x` : second arc supérieur à 39.

   pkilint les refuse, et d'autres vérificateurs les refuseraient aussi. Le spike utilise le PEN de documentation
   32473 (RFC 5612), de la même forme que celui de Vina. → Ajouté aux décisions de T0.
2. **Adresses publiées en nom pleinement qualifié.** pkilint refuse `http://localhost/…` dans AIA et CDP. Les adresses
   de publication viennent de la configuration (VS-175) et sont validées au démarrage.
3. **Le signataire de contenu de Bouncy Castle n'est pas sûr entre fils d'exécution.** Il faut un générateur de jeton
   par requête, ou un pool de signataires (VS-160). Le coût est négligeable devant la signature.
4. **L'inextractibilité est une propriété du module.** Elle se fixe par les attributs de génération PKCS#11, puis se
   prouve par un test qui relit les attributs (`CKA_EXTRACTABLE`, `CKA_NEVER_EXTRACTABLE`). → Critère de VS-152.
5. **Persistance des clés.** Le spike régénère tout à chaque démarrage. VS-152 doit retrouver une clé par étiquette
   (`CKA_LABEL`) ou par identifiant, et l'associer à son certificat. C'est le point délicat de SunPKCS11 : une paire
   générée n'a ni étiquette ni entrée de magasin tant qu'on ne l'y écrit pas.
6. **Clé logicielle d'exportation** : Bouncy Castle écrit une clé EC en SEC1 sans paramètres de courbe, que pyHanko ne
   lit pas. Il faut PKCS#8 (`JcaPKCS8Generator`). Cela ne concerne que les outils de test.
7. **La source de temps n'est pas couverte par ce spike.** L'écart est simulé. La lecture réelle de chrony (VS-161)
   reste à faire, ainsi que la preuve conservée de synchronisation.

## 4. Limites

- SoftHSM2 n'est pas un HSM certifié. Les performances et le comportement en panne d'un HSM réseau, comme la reprise
  de session et la bascule, seront éprouvés par VS-153.
- Une seule instance. L'unicité des numéros de série entre instances repose sur 127 bits aléatoires (probabilité de
  collision négligeable). VS-164 la vérifie entre deux sites.
- SignServer n'a été mesuré qu'à vide (image officielle, sans worker configuré). Son débit de TSA n'a pas été mesuré.

## 5. Reproduire

```bash
spikes/vs-150-moteur-icp/lancer.sh       # construit l'image, exécute verifier.sh ; résultats dans resultats/
CPUS=4 CHARGE_REQUETES=20000 spikes/vs-150-moteur-icp/lancer.sh
```

`resultats/` contient les certificats, CRL et réponses d'essai, `resultats.txt` (verdicts), `charge.json`,
`memoire.json`, `details.log`. Ce dossier est ignoré par git : il contient la clé logicielle d'essai du cachet.
