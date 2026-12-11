# language: fr
@serveur @confiance @VS-156
Fonctionnalité: Console d'exploitation de la confiance
  Le personnel de Vina supervise les services de confiance, révoque un certificat à deux personnes et consulte le
  journal chaîné, par la plateforme qui relaie au connecteur interne des services (VS-ADR-016). Les services décident de
  tout ; la plateforme montre le nom de chaque personne à la place de son identifiant opaque.
  Cas d'usage : SuperviserConfiance, DemanderRevocation, DeciderRevocation, SuivreRevocations, ConsulterJournalConfiance,
  OuvrirIncidentConfiance, SuivreIncidentsConfiance.

  Contexte:
    Étant donné "Alex Tremblay" est officier-securite de la plateforme
    Et "Mia Roy" est officier-securite de la plateforme
    Et le certificat "4f2a91" de l'autorité "signatures" est émis pour "CN=Clinique Rivière-Claire"

  @VS-174
  Scénario: Une révocation demandée par une personne est confirmée par une autre
    Quand "Alex Tremblay" demande la révocation du certificat "4F:2A:91" de "signatures" pour le motif "remplace"
    Alors la réponse a le statut 201
    Et la révocation est "proposee", demandée par "Alex Tremblay"
    Quand "Mia Roy" consulte les révocations à confirmer
    Alors une révocation demandée par "Alex Tremblay" attend une seconde personne
    Quand "Mia Roy" confirme cette révocation
    Alors la réponse a le statut 200
    Et la révocation est confirmée par "Mia Roy"

  @VS-174
  Scénario: La personne qui a demandé la révocation ne peut pas la confirmer
    Quand "Alex Tremblay" demande la révocation du certificat "4f2a91" de "signatures" pour le motif "remplace"
    Et "Alex Tremblay" confirme cette révocation
    Alors la réponse a le statut 403
    Et le problème rendu est de type "meme-personne"

  @VS-174
  Scénario: Une révocation rejetée ne peut plus être confirmée
    Quand "Alex Tremblay" demande la révocation du certificat "4f2a91" de "signatures" pour le motif "remplace"
    Et "Mia Roy" rejette cette révocation
    Alors la réponse a le statut 200
    Quand "Mia Roy" confirme cette révocation
    Alors la réponse a le statut 409

  @VS-164
  Scénario: Un site muet reste listé à la supervision, signalé injoignable
    Étant donné "Lou Bélanger" est auditeur-interne de la plateforme
    Et le site "b" des services de confiance ne répond pas
    Quand "Lou Bélanger" consulte la supervision de la confiance
    Alors la réponse a le statut 200
    Et le site "b" est signalé injoignable

  @VS-155
  Scénario: Le journal nomme les personnes que la plateforme connaît
    Étant donné "Lou Bélanger" est auditeur-interne de la plateforme
    Quand "Alex Tremblay" demande la révocation du certificat "4f2a91" de "signatures" pour le motif "remplace"
    Et le journal de la confiance consigne "revocation-demandee" par l'identifiant de "Alex Tremblay"
    Et "Lou Bélanger" consulte le journal de la confiance
    Alors la réponse a le statut 200
    Et le journal cite cette personne sous le nom "Alex Tremblay"

  @VS-155
  Scénario: L'auditeur exporte le journal signé puis fait vérifier ce même fichier
    Étant donné "Lou Bélanger" est auditeur-interne de la plateforme
    Quand "Lou Bélanger" exporte le journal de la confiance
    Alors la réponse a le statut 200
    Et l'export est au format "vinasign-journal-confiance/2"
    Quand "Lou Bélanger" dépose cet export pour vérification
    Alors la réponse a le statut 200
    Et le verdict de l'export est "integre"

  @VS-155
  Scénario: Un export vide est refusé et un opérateur d'enregistrement ne vérifie pas d'export
    Étant donné "Lou Bélanger" est auditeur-interne de la plateforme
    Et "Noé Gagnon" est operateur-enregistrement de la plateforme
    Quand "Lou Bélanger" dépose un export vide pour vérification
    Alors la réponse a le statut 422
    Et le problème rendu est de type "export-journal-illisible"
    Quand "Noé Gagnon" dépose un export vide pour vérification
    Alors la réponse a le statut 403

  @VS-155
  Scénario: L'auditeur interne ne révoque pas
    Étant donné "Lou Bélanger" est auditeur-interne de la plateforme
    Quand "Lou Bélanger" demande la révocation du certificat "4f2a91" de "signatures" pour le motif "remplace"
    Alors la réponse a le statut 403

  @VS-206
  Scénario: L'officier de sécurité ouvre un incident sur une clé ; la procédure du plan de compromission est indiquée
    Quand "Alex Tremblay" ouvre un incident de cause "cle-unite-horodatage" sur le site "b"
    Alors la réponse a le statut 201
    Et l'incident est ouvert par "Alex Tremblay" et indique une procédure du plan de compromission
    Quand "Mia Roy" consulte les incidents ouverts
    Alors la réponse a le statut 200
    Et un incident ouvert par "Alex Tremblay" est listé

  @VS-206
  Scénario: Un opérateur d'enregistrement lit les incidents ouverts mais n'en ouvre pas
    Étant donné "Noé Gagnon" est operateur-enregistrement de la plateforme
    Quand "Noé Gagnon" ouvre un incident de cause "derive-horloge" sur le site "b"
    Alors la réponse a le statut 403
    Quand "Noé Gagnon" consulte les incidents ouverts
    Alors la réponse a le statut 200
