# language: fr
@serveur @integration
Fonctionnalité: Webhooks des applications clientes
  L'application déclare ses destinations, gardées contre la SSRF et limitées aux événements publiés ; chaque événement
  est livré signé (HMAC horodaté), sans renseignement personnel, tracé, et repris plus tard en cas d'échec.
  Cas d'usage : GererWebhooks, LivrerWebhooks.

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"

  @VS-091
  Scénario: L'événement est livré signé et tracé, puis la destination est retirée
    Quand l'application d'envoi déclare son récepteur de webhooks pour l'événement "enveloppe-envoyee"
    Alors la réponse a le statut 201
    Et le secret de signature est remis une seule fois et conservé chiffré
    Étant donné une enveloppe envoyée par l'application d'envoi à "Alice"
    Quand la tâche de livraison des webhooks passe
    Alors le récepteur reçoit l'événement "enveloppe-envoyee" de l'enveloppe, signé et horodaté
    Et le webhook ne porte aucun renseignement personnel du signataire "Alice"
    Et la livraison est tracée comme acceptée par le récepteur
    Quand l'application d'envoi retire sa destination de webhooks
    Alors la réponse a le statut 204
    Et l'application d'envoi ne liste plus aucune destination de webhooks
    Quand l'application d'envoi retire sa destination de webhooks
    Alors la réponse a le statut 404

  @VS-091
  Scénario: Un refus du destinataire est repris plus tard et tracé
    Étant donné l'application d'envoi a déclaré son récepteur de webhooks
    Et le récepteur de webhooks répond 503
    Et une enveloppe envoyée par l'application d'envoi à "Alice"
    Quand la tâche de livraison des webhooks passe
    Alors la livraison est tracée en échec, avec une reprise prévue plus tard
    Et rien n'est renvoyé avant l'échéance de reprise

  @VS-091
  Plan du scénario: Une destination interne, non chiffrée ou de métadonnées est refusée
    Quand l'application d'envoi déclare un webhook vers "<url>"
    Alors la réponse a le statut 422
    Et le type de problème rendu est "destination-webhook-invalide"

    Exemples:
      | url                            |
      | https://10.0.0.5/h             |
      | http://rh.exemple.ca/h         |
      | https://169.254.169.254/latest |

  @VS-091
  Scénario: Seuls les événements publiés peuvent être souscrits
    Quand l'application d'envoi déclare son récepteur de webhooks pour un événement absent du référentiel
    Alors la réponse a le statut 422
    Et le type de problème rendu est "destination-webhook-invalide"

  @VS-091
  Scénario: Les destinations d'une application lui restent propres, et la portée est exigée
    Étant donné l'application d'envoi a déclaré son récepteur de webhooks
    Quand une autre application consulte les livraisons de cette destination
    Alors la réponse a le statut 404
    Quand l'application d'envoi, sans la portée "webhooks-gerer", liste ses webhooks
    Alors la réponse a le statut 403
