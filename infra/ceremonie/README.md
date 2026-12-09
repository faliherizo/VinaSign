# Cérémonie de clés (VS-154)

L'outil `CeremonieCli` du service `confiance` conduit une cérémonie de clés à partir d'un script. Chaque étape est
exécutée par une personne qui en tient le rôle, puis attestée par un témoin distinct de l'exécutant. L'outil produit
ensuite le procès-verbal.

## Déroulement

1. **Répétition à blanc**, sur SoftHSM2, avec le script et les participants de la production (`--mode=repetition`). Ses
   produits n'ont aucune valeur et sont détruits. Seul son procès-verbal (`proces-verbal.txt`) est conservé.
2. **Production**, sur le HSM de Vina, hors ligne (`--mode=production --repetition=<proces-verbal.txt de la répétition>`).
   L'outil refuse la production :
   - sans le procès-verbal de la répétition ;
   - si ce procès-verbal ne porte pas l'empreinte du même script ;
   - si la répétition n'est pas complète.
3. **Procès-verbal** : il est déposé dans le dossier de sortie.
   - `proces-verbal.txt` est le texte canonique.
   - `proces-verbal.p7s` est sa signature CMS détachée par la clé de la racine.

   L'outil affiche l'empreinte SHA-256 du procès-verbal. Chaque participant la reporte sur l'imprimé et signe cet
   imprimé à la main.

```sh
java -cp vinasign-confiance.jar \
  -Dloader.main=ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure.CeremonieCli \
  org.springframework.boot.loader.launch.PropertiesLauncher \
  --script=creation-racine.json --participants=participants.json --profils=application.yml \
  --module=module-racine.cfg --etiquette=racine-vina --condensat=SHA-384 --racine=racine \
  --sortie=sortie/ --mode=repetition
```

Le PIN du module est demandé à la console. Il n'est jamais passé en argument ni en variable d'environnement.

## Fichiers

| Fichier | Contenu |
|---|---|
| `creation-racine.exemple.json` | Script de création :<br>• constat du poste hors ligne ;<br>• génération et auto-signature de la racine ;<br>• signature des AC « Signatures » et « Infrastructure » sur leur demande PKCS#10 ;<br>• première CRL de la racine. |
| `crl-semestrielle.exemple.json` | CRL semestrielle d'une racine existante. Passer aussi `--certificat-racine=racine.pem`. |
| `crl-revocation-ac.exemple.json` | CRL hors cycle de la racine qui révoque une AC subordonnée compromise ([plan de compromission](../../docs/exploitation/plan-compromission.md)). Passer aussi `--certificat-racine=racine.pem`. |
| `participants.exemple.json` | Rôles à pourvoir. Les noms réels ne sont jamais versionnés. |
| `module-racine.exemple.cfg` | Configuration SunPKCS11. Elle génère une clé de jeton, sensible et non extractible. L'outil refuse toute autre clé. |

Les profils sont ceux de `vinasign.confiance.autorite.profils`, dans la configuration du service. Une cérémonie n'a
donc pas de profil propre.

## Révocations portées par la CRL de la racine

Le paramètre facultatif `revocations` d'une étape `CRL_RACINE_SIGNEE` liste les AC subordonnées révoquées. Les entrées
sont séparées par des espaces, au format `numéro-hex:motif:instant`. Par exemple, `0a1b2c3d:2:2026-12-06T09:00:00Z`
révoque pour `cACompromise`.

- **Motif** : code de RFC 5280 § 5.3.1, de 0 à 10 sauf 7. Le motif 0, non spécifié, n'est pas porté dans la CRL.
- **Instant** : il ne peut pas être postérieur à la signature.
- **Refus** : une entrée illisible refuse l'étape, et rien n'est signé.
- **Cumul** : une CRL est cumulative. Chaque CRL suivante, y compris semestrielle, reprend les révocations précédentes
  tant que le certificat révoqué n'a pas expiré.

## Règles appliquées par l'outil

- Chaque rôle du script est tenu par au moins un participant.
- Le rôle témoin n'exécute aucune étape.
- Les étapes se font dans l'ordre du script.
- Une attestation refusée est redemandée, trois fois au plus. L'action d'une étape n'est jamais rejouée.
- La clé de la racine est générée dans le module. Elle est enregistrée sous son étiquette avec son certificat, et une
  étiquette déjà prise n'est jamais écrasée.
- Une demande d'AC subordonnée doit être signée par sa propre clé (preuve de possession).
- Le procès-verbal ne contient que :
  - les noms et rôles des participants ;
  - pour chaque étape, l'exécutant, le témoin, l'instant et l'empreinte SHA-256 du produit.

## Reste à faire

- Le journal des opérations du service en ligne ne consigne que l'empreinte du procès-verbal. Cette consignation se
  fera au dépôt des produits sur le service en ligne (publication, VS-175).
