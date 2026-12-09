# language: fr
@serveur @acces @bac-a-sable
Fonctionnalité: Réinitialisation du bac à sable
  Sur une plateforme de bac à sable, une application d'un environnement réinitialisable repart d'une organisation vide,
  au même plan ; rien n'est effacé, et une application de production n'est jamais concernée.
  Cas d'usage : ReinitialiserBacASable.

  Contexte:
    Étant donné l'application d'envoi de "Intégrateur"

  @VS-095
  Scénario: L'application repart d'une organisation vide, au même plan, sans rien effacer
    Étant donné l'application d'envoi est d'un environnement réinitialisable
    Et l'application d'envoi a créé une enveloppe
    Quand l'application d'envoi réinitialise son bac à sable
    Alors la réponse a le statut 200
    Et l'application d'envoi est rattachée à une nouvelle organisation, au même plan
    Et l'ancienne enveloppe n'est plus visible de l'application, mais rien n'est effacé

  @VS-095
  Scénario: Une application d'un environnement non réinitialisable ne se réinitialise jamais
    Étant donné l'application d'envoi est d'un environnement non réinitialisable
    Quand l'application d'envoi réinitialise son bac à sable
    Alors la réponse a le statut 403
    Et le type de problème rendu est "bac-a-sable-requis"

  @VS-095
  Scénario: Seule une application cliente réinitialise son bac à sable
    Quand un administrateur d'organisation au portail tente de réinitialiser le bac à sable
    Alors la réponse a le statut 403
