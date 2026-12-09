# language: fr
@serveur @notification @session
Fonctionnalité: Code à usage unique par SMS
  Le téléphone du signataire n'est conservé que chiffré ; le code demandé par SMS arrive au numéro du signataire et
  élève sa session.
  Cas d'usage : EnvoyerCode (SMS), ExpedierSms, AuthentifierParCode.

  @VS-081
  Scénario: Le code par SMS arrive au téléphone chiffré du signataire et élève la session
    Étant donné l'application d'envoi de "Clinique A"
    Et une enveloppe envoyée par l'application d'envoi à "Carole", joignable sur son téléphone
    Alors le téléphone de "Carole" n'est conservé que chiffré
    Étant donné "Carole" a ouvert sa session de signataire
    Quand "Carole" demande un code par le canal "sms"
    Alors la réponse a le statut 202
    Et aucun SMS n'est remis au numéro de "Carole"
    Quand la tâche d'expédition des SMS passe
    Et "Carole" saisit le code reçu par SMS
    Alors le code est accepté
    Et la session de "Carole" atteint le niveau d'authentification "renforce"
