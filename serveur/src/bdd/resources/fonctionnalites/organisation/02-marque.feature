# language: fr
@serveur @organisation
Fonctionnalité: Marque de l'organisation
  L'organisation définit sa marque (contraste calculé, refusé sous 4,5:1 ; logo PNG ; sous-domaine unique), propre à elle ;
  le signataire la reçoit à l'ouverture de sa session.
  Cas d'usage : GererMarque.

  Contexte:
    Étant donné l'application d'envoi de "Clinique Nord"

  @VS-123
  Scénario: La marque se définit, se relit et reste propre à l'organisation
    Quand l'application d'envoi lit sa marque
    Alors la réponse a le statut 404
    Quand l'application d'envoi définit sa marque de couleur "#0b5394", avec un logo PNG et un sous-domaine libre
    Alors la réponse a le statut 200
    Et la marque relue porte la couleur "#0b5394", le logo et le sous-domaine définis
    Quand une application d'une autre organisation lit sa marque
    Alors la réponse a le statut 404
    Quand une application d'une autre organisation définit une marque au même sous-domaine
    Alors la réponse a le statut 409
    Et le type de problème rendu est "sous-domaine-pris"
    Quand une application d'une autre organisation définit une marque sans logo
    Alors la réponse a le statut 200
    Et la marque de l'autre organisation n'a pas de logo

  @VS-123
  Scénario: Redéfinir la marque la remplace
    Étant donné l'application d'envoi définit sa marque de couleur "#0B5394", avec un logo PNG et un sous-domaine libre
    Quand l'application d'envoi définit sa marque de couleur "#000000", avec un logo PNG
    Alors la réponse a le statut 200
    Et la marque relue porte la couleur "#000000"

  @VS-123
  Plan du scénario: Une marque illisible est refusée
    Quand l'application d'envoi définit sa marque de couleur "<couleur>"<logo>
    Alors la réponse a le statut 422
    Et le type de problème rendu est "marque-invalide"

    Exemples:
      | couleur | logo                                          |
      | #777777 |                                               |
      | #000000 | , avec un logo qui n'est pas du base64        |
      | #000000 | , avec un logo qui n'est pas une image PNG    |

  @VS-123
  Scénario: La portée est exigée de l'application ; l'administrateur de l'organisation y accède au portail
    Quand l'application d'envoi, sans la portée "marque-gerer", lit sa marque
    Alors la réponse a le statut 403
    Quand l'administrateur de l'organisation de l'application d'envoi lit sa marque au portail
    Alors la réponse a le statut 404

  @VS-123
  Scénario: Le signataire reçoit la marque à l'ouverture de sa session
    Étant donné l'application d'envoi définit sa marque de couleur "#0b5394", avec un logo PNG
    Et une enveloppe envoyée par l'application d'envoi à "Alice"
    Quand "Alice" ouvre son lien de signature
    Alors la réponse a le statut 200
    Et la session de "Alice" présente la marque de l'organisation, logo compris
