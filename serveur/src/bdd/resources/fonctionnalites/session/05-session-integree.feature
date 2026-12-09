# language: fr
@serveur @session
Fonctionnalité: Session intégrée dans la page d'une application
  L'application obtient, pour un signataire dont c'est le tour, une adresse valable quelques minutes, à usage unique,
  limitée aux actions demandées ; seules les origines déclarées par l'application peuvent l'afficher en iframe.
  Cas d'usage : OuvrirSessionIntegree, AncetresIntegration.

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"
    Et une enveloppe envoyée par l'application d'envoi à "Alice" puis "Bruno", dans cet ordre

  @VS-046
  Scénario: La session intégrée sert une fois, pour les actions demandées, pendant la durée configurée
    Quand l'application d'envoi demande une session intégrée pour "Alice" avec l'action "signer"
    Alors la réponse a le statut 201
    Et la session intégrée expire au terme de la durée configurée
    Quand "Alice" ouvre la session intégrée
    Alors la réponse a le statut 200
    Et la session de "Alice" ne permet que l'action "signer"
    Et la session intégrée ne s'ouvre plus

  @VS-046
  Scénario: Une session intégrée expirée ne s'ouvre pas
    Étant donné l'application d'envoi a obtenu une session intégrée pour "Alice" avec l'action "signer"
    Et la session intégrée a expiré
    Alors la session intégrée ne s'ouvre plus

  @VS-046
  Scénario: La session intégrée n'est ouverte que pour le tour du signataire et des actions connues
    Quand l'application d'envoi demande une session intégrée pour "Bruno" avec l'action "signer"
    Alors la réponse a le statut 409
    Quand l'application d'envoi demande une session intégrée pour "Alice" avec une action absente du référentiel
    Alors la réponse a le statut 422
    Quand l'application d'envoi demande une session intégrée pour "Alice" sans action
    Alors la réponse a le statut 400

  @VS-046
  Scénario: Seule l'application propriétaire de l'enveloppe, avec la portée requise, ouvre une session intégrée
    Quand une autre application de "Clinique A" demande une session intégrée pour "Alice"
    Alors la réponse a le statut 404
    Quand l'application d'envoi, sans la portée "sessions-creer", demande une session intégrée pour "Alice"
    Alors la réponse a le statut 403

  @VS-055
  Scénario: Seules les origines déclarées par l'application peuvent afficher la session intégrée
    Étant donné l'application d'envoi a obtenu une session intégrée pour "Alice" avec l'action "signer"
    Alors aucune page ne peut afficher la session intégrée
    Étant donné l'application d'envoi déclare les origines d'intégration "https://rh.exemple.ca" et "https://a.exemple.ca"
    Alors seules les pages des origines "https://rh.exemple.ca" et "https://a.exemple.ca" peuvent afficher la session intégrée
    Et aucune page ne peut afficher le lien d'invitation de "Alice", ni un jeton inconnu ou absent

  @VS-055
  Scénario: Une application révoquée ne fait plus afficher ses sessions intégrées
    Étant donné l'application d'envoi a obtenu une session intégrée pour "Alice" avec l'action "signer"
    Et l'application d'envoi déclare les origines d'intégration "https://rh.exemple.ca" et "https://a.exemple.ca"
    Et l'application d'envoi est révoquée
    Alors aucune page ne peut afficher la session intégrée
