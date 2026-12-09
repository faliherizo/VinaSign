# language: fr
@serveur @session
Fonctionnalité: Clés d'accès des signataires récurrents
  Après une première authentification renforcée, le signataire enregistre une clé d'accès de son appareil ; elle
  l'authentifie ensuite, au niveau configuré, sur une autre enveloppe de la même organisation. Sans clé, il se rabat sur
  le code.
  Cas d'usage : CleAccesSignataire, NiveauPrealable.

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"
    Et une enveloppe envoyée par l'application d'envoi à "Gabrielle" au niveau d'authentification "renforce"
    Et "Gabrielle" a ouvert sa session de signataire et consenti

  @VS-043
  Scénario: La clé s'enregistre après un code, puis authentifie la même personne sur une autre enveloppe
    Quand "Gabrielle" demande à enregistrer une clé d'accès
    Alors le type de problème rendu est "authentification-prealable-requise"
    Étant donné "Gabrielle" demande un code par le canal "courriel"
    Et "Gabrielle" saisit le code reçu par courriel
    Quand "Gabrielle" enregistre une clé d'accès de son appareil
    Alors la réponse a le statut 204
    Étant donné "Gabrielle" reçoit une nouvelle enveloppe de la même application, à la même adresse, au niveau d'authentification "renforce"
    Et "Gabrielle" a ouvert sa session de signataire et consenti
    Quand "Gabrielle" signe depuis sa session
    Alors la réponse a le statut 403
    Et le type de problème rendu est "authentification-requise"
    Quand "Gabrielle" s'authentifie avec sa clé d'accès
    Alors la réponse a le statut 204
    Et la session de "Gabrielle" atteint le niveau d'authentification "renforce"
    Et la session de "Gabrielle" est authentifiée par clé matérielle
    Quand "Gabrielle" rejoue la même réponse de clé d'accès
    Alors le type de problème rendu est "cle-acces-refusee"
    Quand "Gabrielle" signe depuis sa session
    Alors la réponse a le statut 204

  @VS-043
  Scénario: Sans clé enregistrée, le signataire se rabat sur le code
    Quand "Gabrielle" demande à s'authentifier par clé d'accès
    Alors la réponse a le statut 404
    Et le type de problème rendu est "aucune-cle-acces"

  @VS-043
  Scénario: Une attestation falsifiée est refusée, et une session de signataire est exigée
    Étant donné "Gabrielle" demande un code par le canal "courriel"
    Et "Gabrielle" saisit le code reçu par courriel
    Quand "Gabrielle" présente une attestation falsifiée de clé d'accès
    Alors la réponse a le statut 403
    Quand on demande à s'authentifier par clé d'accès sans session de signataire
    Alors la réponse a le statut 401
