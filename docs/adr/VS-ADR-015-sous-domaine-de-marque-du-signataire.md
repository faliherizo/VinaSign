# VS-ADR-015 — Sous-domaine de marque de l'interface du signataire

- **Statut** : Acceptée (2026-12-10)
- **Date** : 2026-12-10
- **Précise** : [VS-ADR-004](VS-ADR-004-modes-d-integration.md) (modes d'intégration), [VS-ADR-007](VS-ADR-007-authentification-des-signataires.md) (authentification des signataires)
- **Story** : VS-123 (« personnaliser la marque »)

## Contexte et problème

- Une organisation peut déjà retenir un sous-domaine dans sa marque (`clinique-nord`), unique sur la plateforme.
  Jusqu'ici, rien ne s'en servait : l'invitation et la session intégrée menaient toutes à l'adresse commune du signataire.
- Le signataire doit reconnaître l'organisation dans l'adresse elle-même, et pas seulement dans le logo et la couleur.
- Un sous-domaine change l'**origine** de la page. Or les clés d'accès (WebAuthn, VS-043) sont liées à une partie de
  confiance (`rpId`) et le serveur vérifie l'origine de chaque cérémonie.
- Le sous-domaine exige un DNS générique et un certificat joker émis par DNS-01. C'est de l'exploitation : le code doit
  fonctionner avant que ce certificat existe, et sans lui.

## Facteurs de décision

- Aucun lien vers un sous-domaine tant que la plateforme ne le sert pas réellement : pas de lien mort envoyé par courriel.
- Une clé d'accès enregistrée à l'adresse commune reste utilisable depuis le sous-domaine, et inversement.
- L'adresse d'un sous-domaine ne peut pas être détournée vers un autre hôte par la configuration ou par la valeur
  saisie par l'organisation.
- Le choix reste une configuration, jamais une condition dans le métier.

## Options envisagées

1. **Sous-domaine sous le domaine du signataire** (`{sous-domaine}.signer.<domaine>`), adresse donnée par un port commun,
   partie de confiance WebAuthn sur le domaine parent `signer.<domaine>`.
2. **Domaine propre de l'organisation** (`signer.clinique-nord.ca`) : il faut un certificat par client, une preuve de
   détention du domaine et une partie de confiance distincte, donc des clés d'accès non partagées.
3. **Chemin par organisation** (`signer.<domaine>/clinique-nord/…`) : l'origine reste la même, mais l'adresse ne
   distingue presque rien et le cloisonnement des origines par organisation est perdu.

## Décision

Option 1.

- Le port `AdressesSignataire` (contexte `commun`) donne pour une organisation :
  - `de(organisation)` : l'adresse des liens ;
  - `origines(organisation)` : les origines admises.
- Son implémentation `AdresseSignataireParSousDomaine` (contexte `organisation`) lit la marque sous la RLS de
  l'organisation. Elle applique le modèle `vinasign.organisation.url-signataire-sous-domaine`, par exemple
  `https://{sous-domaine}.signer.exemple.ca`.
  - Modèle vide (valeur par défaut) : l'adresse commune.
  - Le modèle est validé au démarrage : `{sous-domaine}` doit ouvrir l'hôte, sans chemin ni information d'utilisateur.
  - Le sous-domaine lui-même est déjà contraint par la marque (`[a-z0-9-]`, 3 à 40 caractères).
- L'invitation par courriel et la session intégrée construisent leurs liens par ce port.
- Une cérémonie WebAuthn admet l'origine configurée et le sous-domaine de l'organisation du signataire. La partie de
  confiance reste `signer.<domaine>`, suffixe enregistrable des deux origines.
- Frontal : un bloc nginx `*.signer.<domaine>` sert le même écran du signataire. Le joker le plus long l'emporte sur celui
  du portail. Il est livré commenté, avec la commande d'émission du certificat.

## Conséquences

- Positives :
  - le signataire voit le nom de l'organisation dans l'adresse ;
  - les clés d'accès sont partagées entre l'adresse commune et les sous-domaines ;
  - le changement est inactif tant que l'exploitation n'a pas émis le certificat joker.
- Négatives :
  - un certificat joker par DNS-01 exige des identifiants de l'API DNS sur le serveur frontal, à protéger comme un secret ;
  - changer le sous-domaine d'une organisation rend caducs les liens déjà envoyés vers l'ancien. Ils restent valides à
    l'adresse commune, puisque le jeton ne dépend pas de l'hôte.
- À faire (exploitation) :
  - émettre le certificat joker ;
  - créer l'enregistrement DNS générique ;
  - renseigner `VINASIGN_SIGNATAIRE_URL_SOUS_DOMAINE` ;
  - décommenter le bloc nginx.
