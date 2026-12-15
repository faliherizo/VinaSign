# Démonstration de VinaSign : comptes, tutoriel et vidéo

> Pour qui présente ou essaie VinaSign sur <https://vinasign.vinaitsolution.com>. Tout ce qui est montré est réel — vrai
> contrat PDF, vrais scellement et horodatage — mais l'autorité de certification est **de démonstration** (absente des listes de confiance
> d'Adobe Reader) et les courriels sont **capturés**, pas délivrés.

## 1. Adresses

| Adresse | À quoi elle sert |
|---|---|
| <https://vinasign.vinaitsolution.com> | vitrine (vidéo de démonstration) et portail : préparer, placer les zones, envoyer, suivre |
| <https://signer.vinasign.vinaitsolution.com> | écran du signataire (on y arrive par le lien du courriel) |
| <https://courriel.vinasign.vinaitsolution.com> | boîte des courriels de la démonstration : invitations des signataires, codes, confirmations |
| <https://id.vinasign.vinaitsolution.com> | page de connexion (Keycloak) ; on y est envoyé par « Se connecter » |

## 2. Comptes

Les mots de passe ne sont **jamais** dans le dépôt : ils sont tirés au hasard sur le serveur et rangés dans
`~/projets/VinaSign/deploy/ovh/secrets/comptes-demo.txt` (lisible du seul compte `deploy`) :

```bash
ssh deploy@51.222.86.37 cat ~/projets/VinaSign/deploy/ovh/secrets/comptes-demo.txt
```

| Compte | Rôle | Écran d'arrivée | Écrans du portail (menu) |
|---|---|---|---|
| `preparation@riviere-claire.vinasign.vinaitsolution.com` | préparatrice et auditrice (Municipalité de Rivière-Claire) | Enveloppes | **Enveloppes** (préparer, placer les zones, envoyer, suivre, télécharger le document final) · **Modèles** (créer un modèle, créer une enveloppe à partir d'un modèle) |
| `admin@riviere-claire.vinasign.vinaitsolution.com` | administratrice de l'organisation (Rivière-Claire) | Facturation | **Facturation** (plan, usage, export CSV) · **Fournisseur de confiance** (qui scelle, par juridiction) · **Marque** (nom, couleur, logo, sous-domaine du signataire) · **Clé de l'organisation** (coffre de la plateforme ou Azure Key Vault de l'organisation, rotation, révocation) |
| `operateur@vinasign.vinaitsolution.com` | opérateur d'enregistrement de Vina (plateforme, sans organisation) | Demandes de cachet | **Demandes de cachet** (approuver ou refuser les cachets d'organisation demandés à l'AC Vina). Sur la démonstration, les services de confiance ne sont pas déployés : l'écran le dit |
| `officier-a@vinasign.vinaitsolution.com`, `officier-b@vinasign.vinaitsolution.com` | officiers de sécurité de Vina (plateforme) | **Console** : Supervision | **Console de la confiance** (voir ci-dessous) : **Supervision** · **Révocations** (A demande, B confirme : la même personne ne peut pas décider) · **Journal** |
| `auditeur@vinasign.vinaitsolution.com` | auditeur interne de Vina (plateforme) | **Console** : Supervision | **Supervision** · **Journal** (lecture, export) |
| `plateforme@vinasign.vinaitsolution.com` | administrateur de la plateforme | Liste de confiance | **Liste de confiance** (ajouter une autorité après comparaison de son empreinte, la retirer avec un motif, historique). Organisations, plans et applications clientes se gèrent **par l'API seulement** |
| `demo` (boîte des courriels) | — | — | <https://courriel.vinasign.vinaitsolution.com> : invitations des signataires, codes, confirmations |

Sans compte, tout visiteur voit **Accueil** (vitrine et vidéo), **Référentiels**, **Vérifier un document**, **État du
service** et **Créer une organisation** (inscription en bac à sable, confirmation reçue dans la boîte des courriels).
Les rôles `preparateur`, `auditeur`, `administrateur-organisation`, `operateur-enregistrement`, `officier-securite`,
`auditeur-interne` et `administrateur-plateforme` ne sont accordés
qu'après le code à usage unique (MFA) : sans lui, les liens correspondants n'apparaissent pas.

**Console de la confiance** ([VS-ADR-016](../adr/VS-ADR-016-console-d-exploitation-de-la-confiance.md)) : elle n'est
jamais publiée sur Internet. Ouvrir un tunnel, puis <http://localhost:8302> :

```bash
ssh -L 8302:127.0.0.1:8302 deploy@51.222.86.37
```

Tant que les services de confiance ne sont pas déployés sur la démonstration (VS-163), chaque écran de la console le dit
(« Aucun service de confiance n'est raccordé »). Les états des maquettes sont rejoués par les scénarios
`bdd/features/confiance/03-console-de-la-confiance.feature`.

Les comptes sont créés par [`deploy/ovh/comptes-demo.sh`](../../deploy/ovh/comptes-demo.sh), relancé à chaque
déploiement sans rien recréer. Un compte ajouté au script y reçoit son mot de passe provisoire, rangé dans
`comptes-demo.txt`.

**Le mot de passe du fichier ne vaut que pour la première connexion.** Dès qu'une personne a choisi le sien et enrôlé
son code, la ligne du fichier ne fonctionne plus. Pour rendre un compte à quelqu'un d'autre, le remettre à l'état de
première connexion : nouveau mot de passe provisoire, code à usage unique retiré, verrouillage levé, ligne remplacée.

```bash
ssh deploy@51.222.86.37 '~/projets/VinaSign/deploy/ovh/comptes-demo.sh --reinitialiser admin@riviere-claire.vinasign.vinaitsolution.com'
ssh deploy@51.222.86.37 '~/projets/VinaSign/deploy/ovh/comptes-demo.sh --reinitialiser'   # tous les comptes
``` Les autres utilisateurs d'une organisation se créent par son administrateur (API `/api/v1/utilisateurs`),
puis leur identité dans Keycloak (`kcadm.sh` dans `vinasign-keycloak`, même courriel).

**Première connexion** : le mot de passe est provisoire. Keycloak demande d'en choisir un (12 caractères au moins), puis
d'**enrôler un code à usage unique** : scanner le code QR avec une application d'authentification (Microsoft
Authenticator, Google Authenticator, 1Password…), puis saisir le code affiché. Chaque connexion suivante demande ce code.
Les signataires, eux, n'ont **pas de compte** : ils signent par le lien personnel reçu par courriel.

## 3. Tutoriel : faire signer un contrat

1. **Se connecter** : sur la vitrine, « Se connecter au portail », avec le compte de la **préparatrice**
   (`preparation@riviere-claire…`). Après Keycloak, le portail ouvre directement « Enveloppes » ; l'administratrice arrive
   sur « Facturation », l'opérateur sur « Demandes de cachet ». La vitrine reste accessible par « Accueil ».
2. **Nouvelle enveloppe** : menu « Enveloppes » › « Nouvelle enveloppe ».
   - Référence : votre numéro de dossier (unique dans l'organisation) ; date limite de signature.
   - Document : un **PDF** ou un **Word** (.docx, converti en PDF/A au dépôt), 25 Mo au plus ; l'antivirus l'analyse.
   - Signataires : nom et courriel de chacun. « Faire signer dans l'ordre » : chacun n'est invité qu'à son tour ; sinon, tous
     en parallèle.
   - « **Placer les signatures sur le document** ».
3. **Placer les zones** : le document s'affiche page par page.
   - Choisir le signataire et le type de zone (signature, initiales, texte, date, case à cocher).
   - Toucher l'endroit voulu : la zone s'y pose. La glisser pour la déplacer, tirer son coin bleu pour la redimensionner.
     Au clavier : flèches pour déplacer, Majuscule + flèches pour la taille, Suppr pour la retirer. « Annuler » et
     « Rétablir » reprennent les 50 derniers gestes.
   - Un signataire sans zone de signature en reçoit une, d'office, en bas de la dernière page.
   - « Enregistrer le brouillon » pour y revenir plus tard, ou « **Envoyer pour signature** ».
4. **Signer** (côté signataire) : ouvrir la boîte <https://courriel.vinasign.vinaitsolution.com>, cliquer le lien de
   l'invitation.
   - Consentir à la signature électronique, lire le document : les zones du signataire y sont repérées.
   - Remplir les champs demandés (date, case…), puis « **Dessiner** » sa signature au doigt, au stylet ou à la souris — ou
     « Taper mon nom » — et « Signer le document ». Les initiales sont apposées par le même geste.
5. **Le document final** : quand tous ont signé, la plateforme appose les signatures, **scelle** le document (PAdES-B-LTA)
   et le fait **horodater** (RFC 3161). Au portail, « Enveloppes » › la référence : le document final s'affiche, avec
   « Télécharger le PDF ». Le certificat de réalisation et le dossier de preuve sont disponibles par l'API.
6. **Vérifier** : n'importe qui, sans compte, peut soumettre le PDF final à `POST /api/v1/verifications`
   (corps `application/pdf`) : la réponse dit s'il est intègre, qui l'a scellé, quand, et à quel niveau.

## 4. La vidéo de la vitrine

La vidéo présente **toute la solution, de A à Z, à vitesse réelle**. Elle est **tournée par un test de bout en bout** :
[`bdd/demo/demonstration.spec.ts`](../../bdd/demo/demonstration.spec.ts), données, textes et narration dans
[`bdd/donnees/demonstration.json`](../../bdd/donnees/demonstration.json). Chaque geste est suivi d'une vérification :
la vidéo ne montre que ce que le test a constaté. Aucune réponse n'est simulée : la console montre les vrais services de
confiance du poste (section 5). Narration en français (voix macOS « Amélie »), sous-titres et chapitres WebVTT.

### Contenu (onze chapitres, chacun ouvert par un carton narré)

| # | Chapitre | Ce qui est montré |
|---|---|---|
| 1 | Découvrir VinaSign | vitrine, « Comment ça marche », état du service, référentiels ; la langue passe à l'anglais et revient, sans rechargement |
| 2 | Créer son organisation | `/inscription` remplie au clavier, courriel de confirmation ouvert dans la boîte du bac à sable, organisation créée |
| 3 | Administrer l'organisation | connexion avec MFA ; facturation ; utilisateurs et rôles par l'API (refus sans MFA, préparatrice invitée) ; application cliente enregistrée (JWKS, portées, origine), jeton par assertion signée, destination de webhooks ; marque (couleur refusée pour contraste, puis enregistrée, sous-domaine) ; clé de l'organisation ; fournisseur de confiance ; horodatage |
| 4 | Modèles d'enveloppe | modèle « fournisseur » à identité renforcée, enveloppe créée à partir du modèle (Word), envoyée |
| 5 | Préparer une enveloppe | contrat **Word** converti en PDF/A, deux signataires dans l'ordre, zones placées à la souris, envoi |
| 6 | Signer | invitation ouverte dans la boîte, consentement, lecture, signature **dessinée** ; second signataire **au clavier** ; fournisseur avec **code à usage unique** reçu par courriel ; **signature intégrée** dans la page de l'application (iframe, avis `ready`, `signed`) |
| 7 | Suivi et document final | scellement PAdES-B-LTA et horodatage vérifiés par le test ; enveloppes terminées, document final page par page |
| 8 | Vérifier, sans compte | `/verifier` avec le PDF final : verdict, rapport technique ; `/confiance` : certificats, CRL, politiques, Adobe Reader |
| 9 | Autorité d'enregistrement | l'opérateur approuve le cachet demandé à l'inscription (« qui demande n'approuve pas ») ; certificat émis |
| 10 | Console de la confiance | supervision réelle (TSA, OCSP, CRL, autorités) ; journal chaîné ; révocation de ce cachet demandée par un officier, refusée à lui-même, confirmée par un second |
| 11 | Intégration | livraisons de webhooks et horodatage d'une empreinte par l'API ; consommation par application à l'écran Horodatage |

Durée du dernier tournage (10 décembre 2026) : 985 s, soit environ 16 min 25 s, cartons d'ouverture et de fin compris, en 11 chapitres. Le tournage dure 975,0 s pour une durée murale du test de 966,0 s, soit un écart de 0,93 %. Le message de `monter` donne ces valeurs à chaque tournage.

### Vitesse réelle, et comment elle est prouvée

- **Au tournage** (`bdd/demo/camera.ts`, `bdd/playwright.demo.config.ts`) : chaque action d'entrée est espacée de
  220 ms (`slowMo`, `DEMO_RALENTI_MS`) ; la saisie se fait caractère par caractère (95 ms) ; la souris se déplace par
  petits pas jusqu'à sa cible ; un **curseur visible** et un halo de clic sont dessinés dans chaque page (Playwright ne
  filme pas le pointeur) ; défilements doux ; pause de lecture de 1,8 s après chaque écran (3,5 s s'il est dense) ;
  chaque narration est dite en entier avant le geste suivant.
- **Au montage** (`bdd/outils/video.mjs monter`) : le tournage est gardé à sa cadence d'origine (25 i/s) — aucun
  `setpts`, `atempo` ni `-r`. `monter` compare la durée de la vidéo du tournage à la durée murale du test et **échoue si
  l'écart dépasse 2 %**.

### Refaire la vidéo

```bash
./infra/demarrer-plateforme.sh --avec-confiance   # base, bacs à sable, services de confiance, serveur relié
./infra/video-demonstration.sh                    # voix, tournage, montage → bdd/medias/demo/ (ajouter « publier » pour l'envoyer)
# ou une à une, .env chargé :
cd bdd
node outils/video.mjs voix       # clips de narration (cache medias/.voix)
node outils/video.mjs tourner    # le test, filmé (démarre au besoin ng serve portail, signataire, confiance)
node outils/video.mjs monter     # medias/demo/vinasign-demo.{mp4,vtt,chapitres.vtt,jpg}
node outils/video.mjs publier    # envoi vers ~/projets/VinaSign/deploy/ovh/medias/demo, monté dans le portail
```

Le contrat Word est produit par `python3 bdd/outils/contrat-word.py` (python-docx), à partir du même texte que
`contrat-services.html`. Les médias ne sont pas versionnés ; sans eux, la vitrine affiche un message à la place du
lecteur et garde la transcription.

## 5. Console avec les services de confiance en local

Sur un poste, la console d'exploitation (`web/projects/confiance`), la page publique `/confiance` et les demandes de
cachet ne montrent de vraies données que si les services de confiance (`confiance/`) tournent et que le serveur y est
relié. Rien n'est simulé : vraie TSA, vraie AC en ligne « signatures » et vrai répondeur OCSP, clés dans SoftHSM2.

```bash
./infra/demarrer-plateforme.sh --avec-confiance   # démarre confiance (infra/demarrer-confiance.sh), puis le serveur relié
cd web && npx ng serve confiance                  # console sur http://localhost:4302
```

- **Ce que génère `infra/demarrer-confiance.sh`** au premier lancement, dans `infra/confiance-locale/etat/` (ignoré par
  git, jamais commité) : un jeton SoftHSM2 propre au dossier (`softhsm2.conf`, PIN tiré au hasard dans `pin`), la
  racine de **développement** (publiée comme AC hors ligne), la clé et le certificat de l'unité d'horodatage, de l'AC
  « signatures » et de son délégué OCSP (générés dans le jeton par `infra/confiance-locale/GenererConfianceLocale.java`),
  le lien mTLS (AC des clients, certificat `localhost` du connecteur interne, certificat client `plateforme-locale` du
  serveur), les politiques du dépôt mises en PDF (`docs/conformite/politiques/publier.sh`, si pandoc est présent), et
  `plateforme.env` : les variables qui relient le serveur (console active, connecteur interne, paquet SSL
  `confiancelocale`, connecteur public pour `/confiance`, cachets d'organisation actifs avec un second jeton).
  `--regenerer` repart de zéro.
- **Origine de la console** : `--avec-confiance` ajoute `http://localhost:4302` (`VINASIGN_CONSOLE_PORT`) à
  `VINASIGN_ORIGINES_AUTORISEES` ; sans elle, toute écriture de la console (demande, confirmation de révocation) est
  refusée par le serveur (« Invalid CORS request »).
- **Base** : `<VINASIGN_DB_NOM>_confiance` (schéma `confiance`) dans le PostgreSQL de `infra/docker-compose.dev.yml`.
- **Ports** : connecteur interne `https://localhost:8343` (mTLS), connecteur public `http://localhost:8381`
  (`VINASIGN_CONFIANCE_PORT_INTERNE`, `VINASIGN_CONFIANCE_PORT_PUBLIC`).
- **Limites honnêtes du poste** : l'horloge n'est pas surveillée par chrony (la TSA l'admet en laboratoire seulement) ;
  les certificats émis portent l'adresse de publication `http://pki.vinasign.test`, non résolue (le domaine refuse un
  hôte de poste).
- **Habilitations** : les services ne connaissent un officier que par l'identifiant opaque que transmet la plateforme ;
  sans habilitation, une révocation est refusée (« Votre habilitation… »). `habiliterConfiance(courriel, role)`
  (`bdd/outils/application.ts`) l'inscrit pour un utilisateur créé par `utilisateurPlateforme`.
- **Un certificat à révoquer** : une inscription en bac à sable (`/inscription`, courriel confirmé) demande le cachet de
  l'organisation ; la tâche le dépose à l'AC en 20 s, l'opérateur d'enregistrement l'approuve dans « Demandes de
  cachet », et le certificat émis apparaît au journal ; deux officiers peuvent alors le révoquer depuis la console.
- **Arrêt** : `kill "$(cat serveur/target/serveur.pid)" "$(cat confiance/target/confiance.pid)"`.
