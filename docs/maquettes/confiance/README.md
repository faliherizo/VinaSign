# Maquettes — piste Confiance (VS-E15 à VS-E20)

Maquettes des écrans de la [feuille de route Confiance](../../architecture/09-Feuille-de-route-confiance.md) : console
d'exploitation de l'ICP Vina, écrans d'organisation du portail, pages publiques. Elles fixent l'intention, les données
et les états avant le code. Elles ne remplacent ni les tests axe-core, ni le contrôle géométrique BDD aux quatre
largeurs.

## Trois surfaces

| Surface | Où | Qui | Pourquoi séparée |
|---|---|---|---|
| **Console d'exploitation** `VinaSign Confiance` | Nouveau projet Angular `web/projects/confiance`, origine propre, servi sur le réseau d'administration seulement | Officier de sécurité, opérateurs, auditeur interne ; MFA | Zone de sécurité de l'ICP (VS-ADR-010) : jamais exposée à Internet ni mêlée au portail des clients |
| **Portail**, section « Confiance » | `web/projects/portail` | Administrateur de l'organisation | Paramètres d'une organisation cliente |
| **Pages publiques** | `web/projects/portail`, routes publiques | Tout destinataire | Vérification et ancres sans compte |

La pastille d'environnement de la console (« Laboratoire », « Production ») est toujours visible : une action en
laboratoire ne doit jamais être confondue avec la production.

## Écrans

| # | Écran | Surface | Stories | États | Intégré (2026-12-11) |
|---|---|---|---|---|---|
| 01 | [Supervision de la confiance](01-supervision.md) | Console | VS-161, VS-164, VS-182, VS-153, VS-206, VS-155 | nominal, dérive d'horloge, ouverture d'incident | Oui : console `web/projects/confiance`, `/supervision` (les trois rôles) ; `GET /api/v1/platform/trust/supervision` relaie chaque site en mTLS. « Ouvrir l'incident » (officier de sécurité) : formulaire en place, cause du référentiel `cause-incident-confiance`, consigné au journal (`incident-ouvert`), lien vers la procédure du plan de compromission si la cause est une clé ; incidents ouverts listés pour les trois rôles ; `GET`/`POST /api/v1/platform/trust/incidents` ; rien n'est publié sur la page d'état ([VS-ADR-016](../../adr/VS-ADR-016-console-d-exploitation-de-la-confiance.md)) |
| 02 | [Demandes de certificats](02-demandes.md) | Console | VS-171, VS-172, VS-156 | à approuver, demandeur bloqué | Oui : console, `/demandes` et `/demandes/{id}` (opérateur d'enregistrement, MFA) ; `GET /api/v1/platform/seal-requests` et `/{id}` rendent organisation vérifiée, nom distinctif, AC, profil, clé dans le module, `peutDecider` et sa raison ; refus motivé par `/refusal-reasons`. L'écran `/cachets` du portail reste pendant la transition ([VS-ADR-016](../../adr/VS-ADR-016-console-d-exploitation-de-la-confiance.md)) |
| 03 | [Révoquer un certificat](03-revocation.md) | Console | VS-174, VS-156 | saisie, second contrôle | Oui : `/revocations` (saisie) et `/revocations/{id}` (second contrôle), officier de sécurité ; `POST /api/v1/platform/trust/revocations`, `…/confirmation`, `…/rejection` relayés au contrôle du service |
| 04 | [Journal des opérations](04-journal.md) | Console | VS-155 | journal filtré | Oui : `/journal` (officier de sécurité, auditeur interne) ; « Exporter (JSON signé) » (format `/2` : ancrages VinaSign Time et sceau horodaté) ; panneau « Vérifier un export » (verdict intègre, rupture au rang N, jeton invalide) |
| 05 | [Fournisseur de confiance](05-fournisseur.md) | Portail | VS-157, VS-171 | choix | Oui : `/fournisseurs` (administrateur de l'organisation) |
| 06 | [Horodatage des applications](06-horodatage.md) | Portail | VS-165 | usage | Oui : `/horodatage` (administrateur de l'organisation) ; ventilation par application dans `GET /api/v1/timestamps/usage` ; l'appel montré est celui de l'OpenAPI (`POST /api/v1/timestamps`, empreinte SHA-256 en JSON) |
| 07 | [VinaSign Verify](07-verify.md) | Public | VS-190, VS-191, VS-192, VS-194 | dépôt, valide, invalide | Oui : `/verifier` (public) ; bouton « Télécharger le rapport (PDF) » après un résultat, sur `POST /api/v1/verifications/rapport` (PDF balisé, PDF/UA-1 selon veraPDF ; textes du référentiel `texte-rapport-verification`) |
| 08 | [Ancres de confiance](08-ancres.md) | Public | VS-175, VS-200, VS-154 | ancres publiées, non publiées | Oui : `/confiance` (public), lien « Ancres de confiance » ; `GET /api/v1/trust-anchors` lit le connecteur public du service `confiance` (`/ac/empreintes`, `/crl/{code}.crl`, `/politiques`) ; sans service relié, la page dit que les ancres ne sont pas encore publiées |

Les autres stories de la piste n'ont pas d'écran. VS-150 à VS-152, VS-160, VS-162, VS-163, VS-170, VS-180 et VS-181
sont des services et protocoles. VS-154 est une cérémonie hors ligne, outillée par script. VS-193 est du stockage.
VS-200 à VS-206 relèvent de la gouvernance.

## Conventions

- **Couleurs** : jetons du thème clair (`web/projects/commun/styles/jetons.css`). Le thème sombre suit les mêmes
  jetons, sans maquette propre.
- **Largeurs** : portable (1280 px) et téléphone (390 px). La tablette (768 px) et le grand écran (1680 px) sont
  contrôlés par la BDD.
- **Composants** : ceux du système de design ([design et accessibilité](../../architecture/design-et-accessibilite.md)).
  Carte, bandeau, pastille, tableau, champ, boutons radio en `fieldset`, `details`. Un tableau trop étroit devient une
  carte par ligne, jamais un défilement de page.
- **États** : toujours un texte doublé d'un symbole (✓, ✕, !, i), jamais la seule couleur.
- **Données** : les valeurs affichées sont des exemples. Chaque liste (motifs, fournisseurs, juridictions, types
  d'opération, états) vient d'un référentiel de l'API dans la langue courante (règle « tout est dynamique »). Les
  routes sont **proposées** ; l'OpenAPI fait foi une fois la story livrée.

## Régénérer

Les SVG sont produits par un script, pour rester cohérents entre écrans et suivre les jetons :

```bash
python3 docs/maquettes/confiance/generer.py   # décrit dans ecrans.py, rendu par generer.py, écrit dans svg/
```

Modifier un écran : éditer `ecrans.py`, puis régénérer.
