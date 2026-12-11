# language: fr
@VINASIGN
Fonctionnalité: Confiance — console d'exploitation (supervision, révocation à double contrôle, journal)
  La console de l'ICP Vina, sur son origine propre, est réservée aux rôles de la plateforme accordés après une
  authentification multifacteur. Elle dit si Vina peut signer, horodater et répondre sur le statut des certificats ;
  une révocation y exige deux personnes ; le journal chaîné s'y consulte et s'exporte. Les états des maquettes
  (docs/maquettes/confiance, écrans 01, 03 et 04) sont rendus par des réponses de maquette des services de confiance ;
  connexion, rôles et référentiels de la plateforme restent ceux du serveur. Le parcours réel est éprouvé par les
  scénarios serveur et ceux des services de confiance.

  Contexte:
    Étant donné "officier" est un utilisateur de la plateforme avec le rôle "officier-securite"

  @VS-164
  Scénario: Sans services de confiance raccordés, la console le dit
    Quand je me connecte à la console avec MFA en tant que "${officier}"
    Et j'ouvre la console sur "/supervision"
    Alors je vois "Aucun service de confiance n'est raccordé"
    Et l'écran est accessible, sans débordement ni superposition

  @VS-164 @VS-161
  Scénario: Supervision nominale, deux sites, accessible à toutes les largeurs
    Étant donné les services de confiance répondent comme la maquette "nominal"
    Quand je me connecte à la console avec MFA en tant que "${officier}"
    Et j'ouvre la console sur "/supervision"
    Alors je vois "VinaSign Time — site a"
    Et je vois "Autorités et clés"
    Et je vois "Racine VinaSign"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-164 @VS-161
  Scénario: Dérive d'horloge du site B : l'émission suspendue est annoncée en alerte
    Étant donné les services de confiance répondent comme la maquette "derive"
    Quand je me connecte à la console avec MFA en tant que "${officier}"
    Et j'ouvre la console sur "/supervision"
    Alors je vois "émission suspendue"
    Et je vois "Refuse d'émettre"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-174 @VS-156
  Scénario: Saisie d'une révocation : certificat retrouvé, motif du référentiel, date exigée par le motif
    Étant donné les services de confiance répondent comme la maquette "saisie"
    Quand je me connecte à la console avec MFA en tant que "${officier}"
    Et j'ouvre la console sur "/revocations"
    Et je saisis "4F:2A:91:0C:7D:13:E8:55" dans le champ "Numéro de série"
    Et je clique sur "Rechercher le certificat"
    Alors je vois "Certificat trouvé"
    Quand je clique sur "Compromission de la clé"
    Alors je vois "Date de compromission présumée"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je clique sur "Demander la révocation"
    Alors je vois "Indiquez la date de compromission présumée"
    Et l'écran est accessible, sans débordement ni superposition

  @VS-174 @VS-156
  Scénario: Second contrôle : la seconde personne relit puis confirme
    Étant donné les services de confiance répondent comme la maquette "second-controle"
    Quand je me connecte à la console avec MFA en tant que "${officier}"
    Et j'ouvre la console sur "/revocations"
    Alors je vois "Révocations en attente d'un second contrôle"
    Quand je clique sur "Relire et décider"
    Alors je vois "Demandée par A. Tremblay"
    Et je vois le bouton "Confirmer la révocation"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je clique sur "Confirmer la révocation"
    Alors je vois "Révocation confirmée par M. Roy"
    Et l'écran est accessible, sans débordement ni superposition

  @VS-155
  Scénario: Journal chaîné, ancré, filtrable et exportable signé, accessible à toutes les largeurs
    Étant donné les services de confiance répondent comme la maquette "journal"
    Quand je me connecte à la console avec MFA en tant que "${officier}"
    Et j'ouvre la console sur "/journal"
    Alors je vois "Chaîne intègre"
    Et je vois "Dernier ancrage par un jeton VinaSign Time"
    Et je vois le bouton "Exporter (JSON signé)"
    Et je vois "Vérifier un export"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-155
  Scénario: Vérifier un export intègre : le verdict est annoncé, avec le sceau et les jetons d'ancrage contrôlés
    Étant donné les services de confiance répondent comme la maquette "export-integre"
    Quand je me connecte à la console avec MFA en tant que "${officier}"
    Et j'ouvre la console sur "/journal"
    Et je clique sur "Vérifier l'export"
    Alors je vois "Aucun fichier choisi"
    Quand je joins l'export du journal "journal-confiance.json" dans le champ "Fichier d'export"
    Et je clique sur "Vérifier l'export"
    Alors je vois "Export intègre"
    Et je vois "Export scellé par VinaSign Time"
    Et je vois "Jetons d'ancrage contrôlés"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-155
  Scénario: Vérifier un export altéré : une alerte nomme l'entrée rompue et dit quoi faire
    Étant donné les services de confiance répondent comme la maquette "export-altere"
    Quand je me connecte à la console avec MFA en tant que "${officier}"
    Et j'ouvre la console sur "/journal"
    Et je joins l'export du journal "journal-confiance.json" dans le champ "Fichier d'export"
    Et je clique sur "Vérifier l'export"
    Alors je vois "Export altéré : chaîne rompue à l'entrée n° 18410"
    Et je vois "réexportez le journal depuis la console et ouvrez un incident de sécurité"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-155
  Scénario: L'auditeur interne lit le journal mais ne révoque pas
    Étant donné "auditeur" est un utilisateur de la plateforme avec le rôle "auditeur-interne"
    Et les services de confiance répondent comme la maquette "journal"
    Quand je me connecte à la console avec MFA en tant que "${auditeur}"
    Et j'ouvre la console sur "/supervision"
    Alors je vois le lien "Journal"
    Et je ne vois pas le lien "Révocations"
