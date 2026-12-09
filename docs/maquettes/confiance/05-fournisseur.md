# 05 — Fournisseur de confiance de l'organisation

- **Application** : portail, section « Confiance »
- **Rôles** : administrateur de l'organisation
- **Stories** : VS-157 (fournisseur par organisation et juridiction), VS-171 (cachet émis par l'AC Vina)

## Intention

L'organisation sait qui signe son cachet et horodate ses documents. VinaSign Trust est le choix par défaut, sans tiers.
Une autorité tierce reste possible par configuration pour une exigence contractuelle. La limite actuelle de
reconnaissance par Adobe est dite franchement.

## États

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Choix du fournisseur de confiance, portable](svg/05-fournisseur-choix-portable.svg) | ![Choix du fournisseur de confiance, téléphone](svg/05-fournisseur-choix-telephone.svg) |

## Données

| Zone | Source (proposée) |
|---|---|
| Fournisseurs | Référentiel `fournisseur-confiance` (attributs : `parDefaut`, `disponible`) |
| Juridiction | Référentiel `juridiction` |
| Cachet actuel | `GET /api/v1/organisation/cachet` |
| Enregistrement | `PUT /api/v1/organisation/confiance` (journalisé ; refusé si le fournisseur n'est pas disponible pour l'organisation) |

## Accessibilité

- Choix exclusifs en boutons radio natifs avec description ; aucune valeur écrite dans le code de l'interface.
- Le bandeau « Ce que voient vos destinataires » est un `role="note"` : information, pas alerte.
