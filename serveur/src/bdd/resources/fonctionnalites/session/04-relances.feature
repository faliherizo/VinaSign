# language: fr
@serveur @session
Fonctionnalité: Relances des signataires
  Quand la fréquence de relance est écoulée, le lien du signataire est réémis (l'ancien est révoqué) avec un courriel de
  relance, jusqu'au nombre maximal configuré.
  Cas d'usage : RelancerSignataires, EmettreLiens (relance).

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"
    Et une enveloppe envoyée par l'application d'envoi à "Alice"

  @VS-082
  Scénario: Une relance réémet le lien une fois la fréquence écoulée
    Étant donné le dernier envoi du lien de "Alice" remonte au-delà de la fréquence de relance
    Quand la tâche des relances passe
    Alors "Alice" reçoit une relance portant un nouveau lien
    Et l'ancien lien de "Alice" ne s'ouvre plus et le nouveau s'ouvre

  @VS-082
  Scénario: Rien n'est relancé avant l'échéance
    Quand la tâche des relances passe
    Alors aucune relance n'est émise

  @VS-082
  Scénario: Au maximum de relances, plus rien n'est envoyé
    Étant donné "Alice" a déjà reçu le nombre maximal de relances
    Et le dernier envoi du lien de "Alice" remonte au-delà de la fréquence de relance
    Quand la tâche des relances passe
    Alors aucune relance n'est émise

  @VS-082 @VS-025
  Scénario: Une enveloppe annulée n'est jamais relancée
    Étant donné le dernier envoi du lien de "Alice" remonte au-delà de la fréquence de relance
    Et l'application d'envoi annule l'enveloppe
    Quand la tâche des relances passe
    Alors aucune relance n'est émise
