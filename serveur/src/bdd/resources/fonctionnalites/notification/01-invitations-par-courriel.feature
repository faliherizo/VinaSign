# language: fr
@serveur @notification
Fonctionnalité: Invitations par courriel
  À chaque lien émis, le signataire reçoit un courriel dans sa langue, avec son lien personnel et sans document joint ;
  le corps qui portait le lien est effacé une fois envoyé. Rien ne part pour une enveloppe annulée.
  Cas d'usage : InviterParCourriel, ExpedierCourriels.

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"

  @VS-080
  Scénario: Chaque signataire invité reçoit dans sa langue son lien personnel, sans pièce jointe
    Étant donné une enveloppe envoyée par l'application d'envoi à "Alice" en "fr" et à "Ann" en "en", en parallèle
    Quand la boîte d'envoi des courriels est expédiée
    Alors "Alice" reçoit un seul courriel, au sujet du modèle "invitation" dans sa langue "fr"
    Et "Ann" reçoit un seul courriel, au sujet du modèle "invitation" dans sa langue "en"
    Et le courriel reçu par "Alice" porte son lien personnel et aucune pièce jointe
    Et le corps des courriels envoyés à "Alice" et "Ann" est effacé
    Quand la boîte d'envoi des courriels est expédiée
    Alors "Alice" reçoit un seul courriel, au sujet du modèle "invitation" dans sa langue "fr"

  @VS-080 @VS-025
  Scénario: Aucune invitation ne part après une annulation, même déjà déposée
    Étant donné une enveloppe envoyée par l'application d'envoi à "Dana"
    Et l'application d'envoi annule l'enveloppe
    Quand la boîte d'envoi des courriels est expédiée
    Alors aucun courriel n'est parvenu à "Dana"
    Et le courriel destiné à "Dana" est abandonné, son corps effacé
