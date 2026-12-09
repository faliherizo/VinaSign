# language: fr
@serveur @signature @VS-034
Fonctionnalité: Signature d'une empreinte sans transmettre le document
  L'application transmet le SHA-256 de son document ; VinaSign rend une signature CMS détachée de son cachet, vérifiable
  avec le document d'origine, sans jamais le recevoir. Seul le fait est consigné au journal d'audit.
  Cas d'usage : SignerEmpreinte.

  Contexte:
    Étant donné "Notes", une application qui fait signer des empreintes
    Et l'application conserve chez elle un document dont elle calcule l'empreinte SHA-256

  Scénario: La signature CMS rendue se vérifie avec le document que VinaSign n'a jamais vu
    Quand "Notes" fait signer l'empreinte de son document
    Alors la réponse a le statut 200
    Et la signature CMS rendue se vérifie avec le document, que VinaSign n'a jamais reçu
    Et la signature est déclarée non horodatée, faute d'autorité d'horodatage configurée
    Et la signature de l'empreinte est consignée au journal d'audit de l'organisation de "Notes"

  Scénario: Sans la portée de signature d'empreinte, la demande est refusée
    Quand "Notes" fait signer l'empreinte de son document avec un jeton sans la portée de signature d'empreinte
    Alors la réponse a le statut 403

  Plan du scénario: Une empreinte mal formée est refusée
    Quand "Notes" fait signer l'empreinte mal formée "<empreinte>"
    Alors la réponse a le statut 400

    Exemples:
      | empreinte                                                        |
      | zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz |
      | abc                                                              |
