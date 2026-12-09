# 02 — Demandes de certificats (autorité d'enregistrement)

- **Application** : console d'exploitation
- **Rôles** : opérateur d'enregistrement
- **Stories** : VS-171 (cachet émis à la vérification de l'organisation), VS-172 (approbation par un opérateur
  distinct), VS-156 (double contrôle)

## Intention

Décider d'une demande avec tout ce qu'il faut sous les yeux :
- l'organisation est-elle vérifiée ?
- quel nom distinctif est demandé ?
- quel profil ?
- la clé est-elle dans le HSM ?

La règle « qui demande n'approuve pas » est rendue évidente avant le clic, pas après.

## États

### Demande à approuver

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Demande à approuver, portable](svg/02-demandes-a-approuver-portable.svg) | ![Demande à approuver, téléphone](svg/02-demandes-a-approuver-telephone.svg) |

### Le demandeur ne peut pas approuver

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Approbation refusée au demandeur, portable](svg/02-demandes-meme-personne-portable.svg) | ![Approbation refusée au demandeur, téléphone](svg/02-demandes-meme-personne-telephone.svg) |

## Données

| Zone | Source (proposée) |
|---|---|
| Liste | `GET /confiance/v1/demandes?etat=a-approuver` |
| Détail | `GET /confiance/v1/demandes/{id}` ; `peutDecider` et sa raison sont calculés par le serveur |
| Motif de refus | Référentiel `motif-refus-certificat` (`<vs-liste-referentiel>`) |
| Décision | `POST /confiance/v1/demandes/{id}/approbation` ou `/refus` (motif obligatoire) |

Le serveur refuse l'approbation par le demandeur (403 avec un problème typé), même si l'écran est contourné. L'écran
ne fait que l'annoncer.

## Accessibilité

- Bouton désactivé accompagné d'un bandeau qui dit pourquoi et quoi faire (3.3.1) ; contraste du bouton désactivé
  conservé.
- « Refuser » sans motif : erreur reliée au champ (`aria-describedby`, `aria-invalid`).
