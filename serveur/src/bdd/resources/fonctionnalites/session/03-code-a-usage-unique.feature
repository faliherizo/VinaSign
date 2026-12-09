# language: fr
@serveur @session @notification
Fonctionnalité: Authentification renforcée par code à usage unique
  Un signataire dont le niveau exigé est renforcé reçoit un code à six chiffres par le canal choisi ; cinq essais, puis
  verrouillage ; le code ne sert qu'une fois. La demande rend la même réponse quel que soit le canal (aucune énumération).
  Cas d'usage : AuthentifierParCode, NiveauPrealable, EnvoyerCode (courriel).

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"
    Et une enveloppe envoyée par l'application d'envoi à "Alice" au niveau d'authentification "renforce"
    Et "Alice" a ouvert sa session de signataire et consenti

  @VS-042
  Scénario: Le code reçu par courriel élève la session, et la signature passe ensuite
    Quand "Alice" signe depuis sa session
    Alors la réponse a le statut 403
    Et le type de problème rendu est "authentification-requise"
    Quand "Alice" demande un code par le canal "courriel"
    Alors la réponse a le statut 202
    Et le code reçu par "Alice" n'est conservé nulle part en clair
    Quand "Alice" saisit le code reçu par courriel
    Alors le code est accepté
    Et la session de "Alice" atteint le niveau d'authentification "renforce"
    Quand "Alice" signe depuis sa session
    Alors la réponse a le statut 204

  @VS-042
  Scénario: Le bon code passe au cinquième essai, puis ne sert plus
    Étant donné "Alice" demande un code par le canal "courriel"
    Quand "Alice" saisit 4 codes erronés
    Alors le code est refusé et il reste 1 essais
    Quand "Alice" saisit le code reçu par courriel
    Alors le code est accepté
    Quand "Alice" saisit le code reçu par courriel
    Alors la réponse a le statut 409

  @VS-042
  Scénario: Cinq erreurs verrouillent le code
    Étant donné "Alice" demande un code par le canal "courriel"
    Quand "Alice" saisit 5 codes erronés
    Et "Alice" saisit le code reçu par courriel
    Alors la réponse a le statut 409
    Et le type de problème rendu est "code-verrouille"

  @VS-042 @VS-081
  Scénario: Un canal que le signataire n'a pas rend la même réponse ; un canal inconnu est refusé
    Quand "Alice" demande un code par le canal "sms"
    Alors la réponse a le statut 202
    Et aucun SMS n'est déposé pour l'organisation de l'application d'envoi
    Quand "Alice" demande un code par un canal absent du référentiel
    Alors la réponse a le statut 422

  @VS-042
  Scénario: Une vérification sans code demandé est refusée
    Quand "Alice" saisit un code sans en avoir demandé
    Alors le type de problème rendu est "code-absent"
