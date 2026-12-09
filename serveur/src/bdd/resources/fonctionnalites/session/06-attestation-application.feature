# language: fr
@serveur @session
Fonctionnalité: Session intégrée attestée par l'application
  L'application atteste son utilisateur par une assertion signée de sa clé : sujet du signataire, seconde preuve récente
  pour le niveau renforcé, usage unique ; la session ouverte part du niveau attesté.
  Cas d'usage : OuvrirSessionIntegree (attestation).

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"
    Et une enveloppe envoyée par l'application d'envoi à son utilisateur "Dre Roy"

  @VS-044
  Scénario: Une attestation valide ouvre une session au niveau attesté et ne sert qu'une fois
    Quand l'application d'envoi demande une session intégrée pour "Dre Roy", attestée au niveau "renforce" par une seconde preuve récente
    Alors la réponse a le statut 201
    Quand "Dre Roy" ouvre la session intégrée
    Alors la réponse a le statut 200
    Et la session ouverte de "Dre Roy" part du niveau d'authentification "renforce"
    Quand l'application d'envoi présente de nouveau la même attestation pour "Dre Roy" au niveau "renforce"
    Alors la réponse a le statut 403
    Et le type de problème rendu est "attestation-refusee"

  @VS-044
  Scénario: Sans attestation valide pour ce signataire, la session est refusée
    Quand l'application d'envoi demande une session intégrée pour "Dre Roy" sans attestation
    Alors le type de problème rendu est "attestation-refusee"
    Quand l'application d'envoi demande une session intégrée pour "Dre Roy", attestée pour un autre utilisateur
    Alors le type de problème rendu est "attestation-refusee"
    Quand l'application d'envoi demande une session intégrée pour "Dre Roy", au niveau "renforce" sans seconde preuve
    Alors la réponse a le statut 403
    Et le type de problème rendu est "attestation-refusee"
