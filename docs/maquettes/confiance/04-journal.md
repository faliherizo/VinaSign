# 04 — Journal des opérations de confiance

- **Application** : console d'exploitation
- **Rôles** : auditeur interne, officier de sécurité (lecture seule pour tous)
- **Stories** : VS-155 (journal chaîné, ancré, exportable)

## Intention

Prouver qu'aucune opération n'a été effacée ni modifiée : chaque entrée porte l'empreinte de la précédente, et la
chaîne est ancrée régulièrement par un jeton VinaSign Time. L'export, signé, se vérifie hors de la console.

## États

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Journal filtré, portable](svg/04-journal-liste-portable.svg) | ![Journal filtré, téléphone](svg/04-journal-liste-telephone.svg) |

## Données

| Zone | Source (proposée) |
|---|---|
| Intégrité | `GET /confiance/v1/journal/integrite` : vérification complète, dernier ancrage |
| Type d'opération | Référentiel `type-operation-confiance` |
| Entrées | `GET /confiance/v1/journal?type=&du=&au=&page=` (pagination par curseur) |
| Export | `GET /confiance/v1/journal/export?…` : JSON signé, avec les jetons d'ancrage |

Aucune donnée personnelle de signataire dans ce journal : les acteurs sont les membres du personnel de Vina, et les
objets sont désignés par numéro de série ou par organisation.

## Accessibilité

- Dates saisies au clavier (`type="date"`), filtres appliqués par un bouton, jamais au changement de focus (3.2.2).
- Empreintes abrégées à l'écran, complètes dans le nom accessible et à l'export.
