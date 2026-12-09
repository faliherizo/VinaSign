# 07 — VinaSign Verify (public)

- **Application** : portail, page publique `/verifier` (aucune connexion)
- **Public** : tout destinataire d'un document signé
- **Stories** : VS-191 (Verify public), VS-190 (liste de confiance VinaSign), VS-192 (validation EN 319 102-1),
  VS-194 (preuves autonomes)

## Intention

C'est la réponse au risque principal de la feuille de route : tant qu'Adobe ne reconnaît pas la racine VinaSign, un
destinataire doit pouvoir vérifier ailleurs, simplement. Le résultat en langage clair vient d'abord ; le rapport
technique est replié.

## États

### Dépôt du document

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Dépôt d'un document à vérifier, portable](svg/07-verify-depot-portable.svg) | ![Dépôt d'un document à vérifier, téléphone](svg/07-verify-depot-telephone.svg) |

### Signatures valides

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Résultat valide, portable](svg/07-verify-valide-portable.svg) | ![Résultat valide, téléphone](svg/07-verify-valide-telephone.svg) |

### Document modifié après signature

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Résultat invalide, portable](svg/07-verify-invalide-portable.svg) | ![Résultat invalide, téléphone](svg/07-verify-invalide-telephone.svg) |

## Données

| Zone | Source (proposée) |
|---|---|
| Vérification | `POST /api/v1/verification` (multipart, public, limité en débit) ; route motivée dans `surface-publique.json` |
| Ancres | Liste de confiance VinaSign versionnée, jamais le magasin de la JVM |
| Libellés des contrôles et des résultats | Référentiels `controle-validation` et `resultat-validation` |
| Rapport PDF | `POST /api/v1/verification/rapport` |

Le document n'est jamais écrit sur disque ni journalisé : il est traité en mémoire, puis oublié. Un test le prouve.

## Accessibilité

- Dépôt au clavier par le bouton « Choisir un fichier » ; le glisser-déposer n'est qu'un raccourci (2.5.7).
- Résultat annoncé par `role="status"` ; résultat négatif par `role="alert"`, avec l'action à faire (3.3.3).
- Rapport technique en `details`/`summary` natif.
