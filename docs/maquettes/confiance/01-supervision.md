# 01 — Supervision de la confiance

- **Application** : console d'exploitation `VinaSign Confiance`
- **Rôles** : officier de sécurité, opérateur, auditeur interne (lecture)
- **Stories** : VS-161 (temps traçable), VS-164 (deux sites, SLO), VS-182 (sondes OCSP et CRL), VS-153 (HSM)

## Intention

Dire en un coup d'œil si Vina peut signer, horodater et répondre sur le statut des certificats. Quand ce n'est pas le
cas, dire ce qui a été fait automatiquement : le site B refuse d'émettre et le site A prend la charge. Dire aussi ce
qu'il reste à faire.

## États

### Tout est nominal

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Supervision nominale, portable](svg/01-supervision-nominal-portable.svg) | ![Supervision nominale, téléphone](svg/01-supervision-nominal-telephone.svg) |

### Dérive d'horloge sur le site B

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Supervision, dérive d'horloge, portable](svg/01-supervision-derive-portable.svg) | ![Supervision, dérive d'horloge, téléphone](svg/01-supervision-derive-telephone.svg) |

## Données

| Zone | Source (proposée) |
|---|---|
| Cartes VinaSign Time | `GET /confiance/v1/supervision/horodatage` : état, écart mesuré, tolérance déclarée, sources, p95 |
| Statut des certificats | `GET /confiance/v1/supervision/statut` : dernière sonde OCSP, numéro et `nextUpdate` de chaque CRL |
| Autorités et clés | `GET /confiance/v1/autorites` : emplacement de la clé (jamais la clé), validité, période d'usage |
| Libellés d'état | Référentiel `etat-service-confiance` |

La tolérance et les seuils d'alerte viennent de la configuration (`@ConfigurationProperties`), jamais de l'écran.

## Comportement

- Rafraîchi toutes les 30 s. Un changement d'état est annoncé par `role="status"` ; une suspension d'émission par
  `role="alert"`, une seule fois.
- « Ouvrir l'incident » crée l'entrée au journal (VS-155) et ouvre la procédure du plan de compromission si la cause
  est une clé (VS-206).
- Aucune action destructive sur cet écran.

## Accessibilité

- Chaque état est un texte doublé d'un symbole (✓, ✕, !) ; la couleur et le filet coloré des cartes ne portent aucune
  information seule (1.4.1).
- Tableaux avec `th scope="col"` ; sur téléphone, une carte par ligne (1.4.10).
- Les mesures numériques gardent leur unité dans le texte (« +0,38 ms »), lisible par un lecteur d'écran.
