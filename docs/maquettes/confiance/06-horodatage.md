# 06 — Horodatage pour les applications de l'organisation

- **Application** : portail, section « Confiance »
- **Rôles** : administrateur de l'organisation
- **Stories** : VS-165 (horodatage offert aux tiers : portée, quota, mesure)

## Intention

Montrer la consommation de jetons d'horodatage par application et le quota du plan, avec l'appel à intégrer.

## États

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Usage de l'horodatage, portable](svg/06-horodatage-usage-portable.svg) | ![Usage de l'horodatage, téléphone](svg/06-horodatage-usage-telephone.svg) |

## Données

| Zone | Source (proposée) |
|---|---|
| Quota et usage | `GET /api/v1/horodatage/usage?mois=` (unités facturées, VS-121) |
| Par application | même réponse, ventilée par client OAuth |
| Appel | `POST /api/v1/horodatage` (portée `horodatage`, corps `application/timestamp-query`) |

## Accessibilité

- Le bloc de code est un `pre` focalisable dans une région défilante sur téléphone (1.4.10).
