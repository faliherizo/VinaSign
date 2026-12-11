# language: fr
@serveur @signature @VS-191
Fonctionnalité: Rapport PDF de la vérification publique (VinaSign Verify)
  Un tiers, sans compte, demande le rapport PDF du document qu'il vient de vérifier. Le rapport reprend le même résultat
  que la vérification : le verdict en langage clair d'abord, puis l'empreinte SHA-256 du document, la date de
  vérification, la version de la liste de confiance, le détail des contrôles avec les libellés des référentiels dans la
  langue demandée, et ce que le rapport n'atteste pas. Le document n'est gardé que le temps de la requête.
  Cas d'usage : ProduireRapportVerification.

  Scénario: Un PDF modifié après son scellement reçoit un rapport qui le dit, avec l'action à faire
    Étant donné un PDF scellé par le cachet de la plateforme
    Et un octet couvert par le sceau du PDF est modifié
    Quand un tiers sans compte demande le rapport PDF de ce PDF en "fr"
    Alors le rapport PDF dit "Ce document a été modifié après sa signature, ou une signature est invalide."
    Et le rapport PDF dit "Ne vous y fiez pas : demandez l'original à l'expéditeur."
    Et le rapport PDF porte l'empreinte SHA-256 du PDF vérifié et la version de la liste de confiance
    Et le rapport PDF dit "Ce que ce rapport n'atteste pas"

  Scénario: Le rapport d'un PDF scellé détaille chaque contrôle dans la langue demandée
    Étant donné un PDF scellé par le cachet de la plateforme
    Quand un tiers sans compte demande le rapport PDF de ce PDF en "en"
    Alors le rapport PDF dit "Checks in detail"
    Et le rapport PDF dit "ETSI EN 319 102-1 validation"
    Et chaque contrôle du rapport PDF porte le libellé de son résultat de validation au référentiel

  Scénario: Un PDF jamais signé reçoit un rapport sans contrôle
    Étant donné un PDF jamais signé
    Quand un tiers sans compte demande le rapport PDF de ce PDF en "fr"
    Alors le rapport PDF dit "Ce document ne contient aucune signature électronique."
    Et le rapport PDF dit "Aucune signature à contrôler."

  Scénario: Un fichier qui n'est pas un PDF ne reçoit pas de rapport
    Quand un tiers sans compte demande le rapport PDF d'un fichier qui n'est pas un PDF
    Alors la réponse a le statut 400
