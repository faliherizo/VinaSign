# VS-ADR-012 — Certificat individuel éphémère émis sur identité vérifiée

- **Statut** : Proposé
- **Date** : 2026-12-06
- **Précise** : [VS-ADR-010](VS-ADR-010-services-de-confiance-operes-par-vina.md), § AC émettrice « Signatures » (certificats
  individuels)
- **Story** : VS-173 (consommée par VS-130, signature avancée PAdES personnelle)

## Contexte et problème

- Une signature avancée exige un certificat qui désigne le signataire, et une clé sous son seul contrôle. VS-130
  prévoyait une AC partenaire ; VS-ADR-010 la remplace par l'AC « Signatures » de Vina.
- L'autorité d'enregistrement de VS-172 décide **à deux personnes** : un opérateur dépose, un autre approuve. Ce délai
  convient au cachet d'une organisation (valide trois ans), pas à un signataire qui signe maintenant.
- L'identité du signataire est vérifiée par la plateforme avec un fournisseur de vérification d'identité (VS-131) :
  méthode, niveau d'assurance, référence de la vérification. Ce résultat tient lieu de vérification d'enregistrement.
- La clé ne doit jamais sortir d'un module cryptographique, ni servir au-delà de la signature pour laquelle elle a été
  créée.

## Facteurs de décision

- Pas d'opérateur humain sur le chemin de la signature, sans affaiblir la vérification d'enregistrement.
- Une clé compromise, ou un certificat émis à tort, doit avoir une portée minimale dans le temps.
- Aucune donnée personnelle au journal de confiance (le sujet nomme une personne).
- Le choix des profils, des niveaux d'assurance et des durées est une configuration, jamais une constante.

## Options envisagées

1. **Passer par l'autorité d'enregistrement à deux personnes.** Elle est conforme, mais le signataire attend un
   opérateur : inutilisable en signature.
2. **Certificat individuel de longue durée, émis une fois par personne, clé conservée.** Il faut alors gérer la
   révocation, le renouvellement et la garde d'une clé par personne, ainsi que son activation à chaque signature
   (signature à distance, EN 419 241). C'est un service à part entière, hors de portée du jalon T3.
3. **Certificat éphémère émis automatiquement sur attestation d'identité fraîche, clé à usage unique (retenue).**

## Décision

- **Service `confiance`**, contexte `enregistrement` : route interne `POST /interne/v1/enregistrement/certificats-individuels`
  (mTLS, plateforme seulement). Le certificat est émis sans opérateur si toutes ces conditions tiennent :
  - le profil est ouvert à l'émission individuelle pour cette AC (`vinasign.confiance.enregistrement.individuel.admissibles`),
    liste distincte de celle de l'enregistrement à deux personnes ;
  - l'attestation d'identité porte un niveau d'assurance accepté (`…individuel.assurances`) ;
  - l'attestation est **fraîche** : vérifiée il y a moins de `…individuel.fraicheur` (défaut 15 minutes), jamais dans
    le futur ;
  - la preuve de possession de la clé (PKCS#10) est valide ;
  - la validité du profil ne dépasse pas `…individuel.validite-maximale` (défaut une heure). Le service **refuse de
    démarrer** sinon : un profil long ne peut pas devenir éphémère par erreur.
- **Journal de confiance** : `certificat-individuel-emis` porte l'AC, le profil, le numéro de série, le fournisseur, la
  méthode, le niveau d'assurance et la référence de la vérification d'identité. **Jamais le sujet.**
- **Plateforme `serveur`** : la clé EC P-256 est générée non extractible dans le module PKCS#11 de la plateforme, sous
  une étiquette unique, puis la demande PKCS#10 est déposée. Après la signature, la clé est **détruite** dans le module,
  y compris si l'émission ou la signature échoue.
- Le certificat entre au registre de l'AC (statut OCSP, CRL) comme tout autre : il reste vérifiable après son expiration
  par les données de validation à long terme du document (VS-194).

## Conséquences

- **Positives**
  - Aucun opérateur sur le chemin de la signature ; la vérification d'enregistrement est celle du fournisseur
    d'identité, attestée et tracée.
  - Une clé ne signe qu'une fois, et un certificat émis à tort expire en une heure au plus.
  - Pas de garde de clé par personne, ni de renouvellement.
- **Négatives**
  - Un certificat par signature : le registre de l'AC et ses CRL grossissent avec le volume. Les CRL ne portent que les
    certificats révoqués encore valides, donc l'effet sur leur taille reste borné.
  - La plateforme est de confiance pour l'attestation d'identité : une plateforme compromise peut obtenir des
    certificats au nom de tiers. Le risque est R17 de l'analyse de risques (VS-201) ; la référence de la vérification
    au journal permet le contrôle a posteriori auprès du fournisseur.
  - Le contrôle exclusif de la clé par le signataire repose sur son authentification à la session (identité vérifiée,
    `amr=idv`) au moment de la signature. VS-130 doit déclencher la génération dans cette session, et non à la
    finalisation de l'enveloppe.
- **À fixer** : niveaux d'assurance acceptés et durée de validité définitive dans la PC (VS-200) ; profil ETSI EN
  319 412-2 complet (`lint_etsi_cert`) avec la CP 1.0.
