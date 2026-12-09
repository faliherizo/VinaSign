# language: fr
@serveur @facturation
Fonctionnalité: Abonnement payé chez le prestataire de paiement
  L'administrateur de l'organisation est envoyé sur la page de paiement hébergée du prestataire ; les événements signés
  du prestataire, traités une seule fois, tiennent l'abonnement, le plan et les factures à jour ; la fin de l'abonnement
  ramène le plan d'origine. Aucun numéro de carte ne transite par VinaSign.
  Cas d'usage : GererAbonnement.

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"
    Et l'organisation de l'application d'envoi n'a encore aucun plan payé

  @VS-121
  Scénario: Le plan payé suit les événements du prestataire
    Quand son administrateur part payer le plan "professionnel"
    Alors il est envoyé sur la page de paiement hébergée du prestataire
    Quand son administrateur demande à gérer son abonnement chez le prestataire
    Alors la réponse a le statut 404
    Quand le prestataire confirme le paiement du plan "professionnel"
    Alors la réponse a le statut 204
    Quand le prestataire livre une seconde fois le même événement
    Alors la réponse a le statut 204
    Et l'organisation est au plan "professionnel" et son abonnement est "actif"
    Quand le prestataire signale une facture payée
    Alors la facture figure, avec son montant, dans la situation de l'organisation
    Quand le prestataire signale le passage au prix du plan "entreprise"
    Alors l'organisation est au plan "entreprise" et son abonnement est "actif"
    Quand son administrateur demande à gérer son abonnement chez le prestataire
    Alors il est envoyé sur le portail de gestion hébergé du prestataire
    Quand le prestataire signale la fin de l'abonnement
    Alors l'organisation revient à son plan d'origine et son abonnement est "termine"

  @VS-121
  Scénario: Un événement non signé, un client inconnu ou un appel hors administration sont sans effet
    Quand un événement de paiement arrive avec une signature invalide
    Alors la réponse a le statut 403
    Quand le prestataire signale une facture d'un client inconnu
    Alors la réponse a le statut 204
    Quand une application de l'organisation consulte sa facturation
    Alors la réponse a le statut 403
    Quand son administrateur part payer un plan absent du référentiel
    Alors la réponse a le statut 422

  @VS-121
  Scénario: Chaque état d'abonnement a son libellé au référentiel
    Alors chaque état de la machine d'abonnement a son libellé au référentiel
