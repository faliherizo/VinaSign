# language: fr
@serveur @notification
Fonctionnalité: Confirmation de la signature aux signataires
  Une fois l'enveloppe complétée, chaque signataire joignable par courriel en est avisé dans sa langue.
  Cas d'usage : ConfirmerParCourriel, ExpedierCourriels.

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"
    Et une enveloppe envoyée par l'application d'envoi à "Alice"
    Et "Alice" a ouvert sa session de signataire et consenti
    Et "Alice" a signé depuis sa session

  @VS-080
  Scénario: À la complétion, la confirmation est déposée pour le signataire, dans sa langue
    Quand la tâche de finalisation des enveloppes passe
    Alors la confirmation du modèle "confirmation" est déposée pour "Alice" dans sa langue "fr"

  # Défaut : courriel_dus (changeset 018-relances) abandonne tout courriel non envoyé d'une enveloppe « terminee » ;
  # la confirmation, déposée précisément quand l'enveloppe devient « terminee », n'est donc jamais envoyée.
  @VS-080 @defaut
  Scénario: À la complétion, le signataire reçoit la confirmation dans sa langue
    Étant donné la boîte d'envoi des courriels est expédiée
    Quand la tâche de finalisation des enveloppes passe
    Et la boîte d'envoi des courriels est expédiée
    Alors "Alice" a reçu, après son invitation, le courriel du modèle "confirmation" dans sa langue "fr"
