# VinaSign — services de confiance

Horodatage, autorité de certification et statut des certificats, opérés par Vina sans tiers
([VS-ADR-010](../docs/adr/VS-ADR-010-services-de-confiance-operes-par-vina.md),
[feuille de route](../docs/architecture/09-Feuille-de-route-confiance.md)). Déployable séparé de la plateforme :
son propre schéma, son propre réseau, sa propre image.

## Deux connecteurs

| Connecteur | Port (défaut) | Protocole | Qui | Routes |
|---|---|---|---|---|
| Interne | `VINASIGN_CONFIANCE_PORT_INTERNE` (8443) | TLS, certificat client **exigé** | La plateforme, dont le CN figure dans `VINASIGN_CONFIANCE_CLIENTS_AUTORISES` | Toutes ; rôle `PLATEFORME` requis |
| Public | `VINASIGN_CONFIANCE_PORT_PUBLIC` (8080) | HTTP (TLS terminé par le frontal) | Tout le monde | Seules les méthodes `@RoutePublique` ; 404 pour le reste |

- Une requête est classée par le **port qui l'a reçue**, jamais par un en-tête.
- Chaque route publique figure, motivée, dans
  [`securite/donnees/surface-publique-confiance.json`](../securite/donnees/surface-publique-confiance.json).
  `SurfacePubliqueTest` refuse une route publique non déclarée, et une déclaration sans route.
- Un client signé par l'AC des clients mais absent de la liste reçoit 403. Sans certificat, ou avec un certificat d'une
  autre AC, la poignée de main TLS échoue.

## Configuration (environnement)

| Variable | Rôle |
|---|---|
| `VINASIGN_CONFIANCE_BD_URL`, `_BD_UTILISATEUR`, `_BD_MOT_DE_PASSE` | Base du service. Le schéma `confiance` est créé par le provisionnement ; Liquibase y écrit ses tables |
| `VINASIGN_CONFIANCE_TLS_CERTIFICAT`, `_TLS_CLE` | Certificat et clé (PEM, PKCS#8) du connecteur interne |
| `VINASIGN_CONFIANCE_TLS_AC_CLIENTS` | AC des certificats clients admis (PEM) |
| `VINASIGN_CONFIANCE_CLIENTS_AUTORISES` | CN admis, séparés par des virgules. Une liste vide empêche le démarrage |
| `VINASIGN_CONFIANCE_PORT_INTERNE`, `_PORT_PUBLIC` | Ports des deux connecteurs |

## Vérifier

```bash
cd confiance && JAVA_HOME=$(/usr/libexec/java_home -v 21) mvn verify   # tests, ArchUnit, couverture par classe
mvn -Pmutation verify                                                   # PIT, MSI ≥ 80 %
node ../qualite/cliquet.mjs --module confiance                          # aucune baisse
```
