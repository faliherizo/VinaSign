# language: fr
@serveur @confiance @VS-157
Fonctionnalité: Fournisseur de confiance choisi par l'organisation, par juridiction
  Les fournisseurs de confiance sont les valeurs du référentiel « fournisseur-confiance » ; chacune désigne un adaptateur
  configuré sur la plateforme. Sans choix, VinaSign Trust signe et horodate. L'administrateur de l'organisation choisit
  un fournisseur actif, qui couvre la juridiction et dont l'adaptateur est configuré ; un fournisseur ajouté en base est
  choisissable aussitôt, sans redéploiement, et la signature de l'organisation passe par lui.
  Cas d'usage : ChoisirFournisseurConfiance, ResoudreFournisseurConfiance, SignerEmpreinte.

  Contexte:
    Étant donné "Notes", une application qui fait signer des empreintes
    Et l'application conserve chez elle un document dont elle calcule l'empreinte SHA-256

  Scénario: Sans choix, VinaSign Trust sert chaque juridiction du référentiel
    Quand l'administrateur de l'organisation de "Notes" consulte ses fournisseurs de confiance
    Alors la réponse a le statut 200
    Et chaque juridiction active du référentiel est servie par "vinasign-trust", fournisseur par défaut

  Scénario: Un fournisseur ajouté en base pour l'organisation se choisit sans redéploiement et signe pour elle
    Étant donné un fournisseur de confiance propre à l'organisation de "Notes", servi par l'adaptateur "vinasign-trust", pour le Québec
    Quand l'administrateur de l'organisation de "Notes" le choisit pour la juridiction "ca-qc"
    Alors la réponse a le statut 200
    Et ce fournisseur est le fournisseur choisi de "Notes" pour la juridiction "ca-qc"
    Et le choix est consigné au journal d'audit de l'organisation de "Notes"
    Quand "Notes" fait signer l'empreinte de son document
    Alors la réponse a le statut 200
    Et la signature CMS rendue se vérifie avec le document, que VinaSign n'a jamais reçu

  Scénario: Un fournisseur hors de sa juridiction ou sans adaptateur configuré n'est pas choisi
    Étant donné un fournisseur de confiance propre à l'organisation de "Notes", servi par l'adaptateur "vinasign-trust", pour le Québec
    Quand l'administrateur de l'organisation de "Notes" le choisit pour la juridiction "ca"
    Alors la réponse a le statut 422
    Et le type de problème rendu est "fournisseur-hors-juridiction"
    Étant donné un fournisseur de confiance propre à l'organisation de "Notes", servi par l'adaptateur "non-deploye", pour le Québec
    Quand l'administrateur de l'organisation de "Notes" le choisit pour la juridiction "ca-qc"
    Alors la réponse a le statut 422
    Et le type de problème rendu est "fournisseur-non-configure"
