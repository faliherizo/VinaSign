# language: fr
@confiance @VS-172
Fonctionnalité: Approbation des demandes de certificat par l'autorité d'enregistrement
  La plateforme dépose la demande d'une organisation vérifiée ; un opérateur d'enregistrement distinct du demandeur
  l'approuve ou la refuse avec un motif du référentiel. Chaque étape est tracée au journal de confiance, sans le sujet.

  Contexte:
    Étant donné une demande de cachet d'organisation déposée par l'opérateur "op-dupuis"

  Scénario: Une demande approuvée par un second opérateur reçoit son cachet
    Quand l'opérateur "op-tremblay" approuve la demande
    Alors un cachet signé par l'AC Signatures est délivré pour la clé de la demande
    Et la demande est "approuvee"
    Et le journal trace le dépôt par "op-dupuis" puis la décision par "op-tremblay", sans le sujet

  Scénario: Le demandeur ne décide pas sa propre demande
    Quand l'opérateur "op-dupuis" approuve la demande
    Alors la décision est refusée avec le statut 403
    Et la demande est "en-attente"

  Scénario: Un refus porte un motif du référentiel
    Quand l'opérateur "op-tremblay" refuse la demande pour le motif "pieces-insuffisantes"
    Alors la demande est "refusee"
    Et le journal trace le dépôt par "op-dupuis" puis la décision par "op-tremblay", sans le sujet

  Scénario: Un motif absent du référentiel ne motive pas un refus
    Quand l'opérateur "op-tremblay" refuse la demande pour le motif "parce-que"
    Alors la décision est refusée avec le statut 422
    Et la demande est "en-attente"

  Scénario: Une demande décidée ne se décide plus
    Étant donné l'opérateur "op-tremblay" refuse la demande pour le motif "sujet-incorrect"
    Quand l'opérateur "op-gagnon" approuve la demande
    Alors la décision est refusée avec le statut 409
    Et la demande est "refusee"

  Scénario: Un certificat d'AC ne se demande pas à l'enregistrement
    Quand la plateforme dépose une demande de profil "ac-emettrice"
    Alors le dépôt est refusé avec le statut 422
