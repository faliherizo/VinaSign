# 08 — Ancres de confiance (dépôt public)

- **Application** : portail, page publique `/confiance` ; fichiers servis par le service `confiance`
- **Public** : destinataires, services informatiques des organisations clientes, auditeurs
- **Stories** : VS-175 (publication), VS-200 (politiques publiées), VS-154 (procès-verbal de cérémonie)

## Intention

Permettre à quiconque de récupérer et d'authentifier la racine VinaSign, les CRL et les politiques. La comparaison
d'empreintes avant installation est la consigne principale. La marche à suivre pour Adobe Reader compense l'absence
d'inscription à l'AATL avant T4.

## États

| Portable (1280 px) | Téléphone (390 px) |
|---|---|
| ![Ancres publiées, portable](svg/08-ancres-liste-portable.svg) | ![Ancres publiées, téléphone](svg/08-ancres-liste-telephone.svg) |

## Données

| Zone | Source (proposée) |
|---|---|
| Certificats | `GET /confiance/v1/publication/certificats` (empreinte SHA-256 calculée par le serveur) ; fichiers `GET /ac/*.cer` |
| CRL | `GET /crl/*.crl` ; `nextUpdate` lu dans la CRL |
| Politiques | Documents versionnés (`GET /politiques/*`) |

## Accessibilité

- Empreintes en chasse fixe, groupées par deux caractères, lisibles et copiables en entier.
- Liens de téléchargement au nom explicite (« racine-2026.cer »), format et taille annoncés.
