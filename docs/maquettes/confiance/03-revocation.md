# 03 — Révoquer un certificat (double contrôle)

- **Application** : console d'exploitation
- **Rôles** : officier de sécurité (demande) ; une seconde personne habilitée (confirmation)
- **Stories** : VS-174 (révocation, motifs RFC 5280, effet en OCSP et CRL), VS-156 (double contrôle)

## Intention

Une révocation est irréversible. Le parcours la rend délibérée :
1. Retrouver le certificat par son numéro de série et le montrer.
2. Choisir le motif.
3. Annoncer l'effet et le délai de publication.
4. Exiger qu'une seconde personne confirme. Rien n'est publié avant.

## États

### Saisie de la révocation

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Saisie d'une révocation, portable](svg/03-revocation-saisie-portable.svg) | ![Saisie d'une révocation, téléphone](svg/03-revocation-saisie-telephone.svg) |

### En attente du second contrôle

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Révocation à confirmer, portable](svg/03-revocation-second-controle-portable.svg) | ![Révocation à confirmer, téléphone](svg/03-revocation-second-controle-telephone.svg) |

## Données

| Zone | Source (proposée) |
|---|---|
| Certificat | `GET /confiance/v1/certificats/{numeroSerie}` |
| Motifs | Référentiel `motif-revocation` : code RFC 5280 en attribut, libellé et description par langue |
| Demande | `POST /confiance/v1/revocations` → état `en-attente-de-controle` |
| Confirmation | `POST /confiance/v1/revocations/{id}/confirmation` (personne différente, MFA récente) ; `/rejet` |

La date de compromission n'est demandée que pour un motif dont l'attribut `exigeDateCompromission` est vrai. Ce n'est
jamais une condition écrite dans l'interface.

## Accessibilité

- Progression en liste ordonnée, étape courante `aria-current="step"`, étapes faites annoncées en texte.
- Motifs en `fieldset`/`legend` avec description reliée à chaque bouton radio.
- Bouton « danger » doublé d'un libellé explicite (« Demander la révocation »), jamais « OK » (2.4.6, 3.3.4).
