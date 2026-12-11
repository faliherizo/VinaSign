# language: fr
@serveur @confiance @organisation @VS-171
Fonctionnalité: Cachet d'une organisation émis par l'AC Vina
  L'organisation vérifiée par la plateforme a son cachet demandé ; une tâche génère sa clé dans le module de la plateforme,
  dépose la demande PKCS#10 en mTLS à l'autorité d'enregistrement des services de confiance, puis installe le certificat
  délivré auprès de la clé. L'approbation revient à un opérateur distinct de l'administrateur qui a validé l'organisation.
  Avant l'échéance, le cachet est renouvelé ; un refus ou une échéance sans successeur sont signalés. Une fois émis, le
  cachet signe au nom de l'organisation, à la place de celui de la plateforme.
  Cas d'usage : InscrireOrganisation, DemanderCachetOrganisation, SuivreCachetsOrganisation, DeciderCachetOrganisation,
  SignerEmpreinte.

  Contexte:
    Étant donné "compta" a demandé l'inscription de l'organisation "Pharmacie, Est" pour son domaine, en "fr"
    Et "compta" consulte sa demande d'inscription
    Et "compta" confirme son courriel
    Et l'enregistrement DNS demandé est publié
    Et "compta" demande la vérification de son domaine
    Quand l'administrateur de la plateforme valide la demande de "compta"
    Alors le cachet de l'organisation de "compta" est demandé au nom de l'administrateur qui l'a validée

  Scénario: Le cachet est déposé, approuvé par un opérateur distinct, puis installé auprès de sa clé
    Quand la tâche des cachets passe
    Alors l'autorité d'enregistrement a reçu la demande du cachet de "compta", signée par sa clé, au nom de ce validateur
    Et le cachet de l'organisation de "compta" est à l'étape "depose"
    Quand un opérateur d'enregistrement approuve le cachet de "compta" pour 400 jours
    Et la tâche des cachets passe
    Alors le cachet de l'organisation de "compta" est à l'étape "emis"
    Et le certificat délivré est installé auprès de la clé du cachet de "compta"
    Et une empreinte signée pour l'organisation de "compta" porte son propre cachet, vérifiable avec le document
    Et un PDF finalisé pour l'organisation de "compta" est scellé par son propre cachet

  Scénario: Un refus est enregistré avec son motif et signalé
    Quand la tâche des cachets passe
    Et un opérateur d'enregistrement refuse le cachet de "compta" pour le motif "identite-non-verifiee"
    Et la tâche des cachets passe
    Alors le cachet de l'organisation de "compta" est à l'étape "refuse"
    Et une alerte « refus » des cachets a été levée

  Scénario: Avant l'échéance, le cachet est renouvelé et l'ancien remplacé
    Quand la tâche des cachets passe
    Et un opérateur d'enregistrement approuve le cachet de "compta" pour 5 jours
    Et la tâche des cachets passe
    Alors un renouvellement du cachet de "compta" est demandé au nom de la plateforme
    Et une alerte « echeance » des cachets a été levée
    Quand la tâche des cachets passe
    Et un opérateur d'enregistrement approuve le cachet de "compta" pour 400 jours
    Et la tâche des cachets passe
    Alors le cachet de l'organisation de "compta" est à l'étape "emis"
    Et le cachet précédent de "compta" est remplacé
    Et une empreinte signée pour l'organisation de "compta" porte son propre cachet, vérifiable avec le document

  Scénario: Un opérateur distinct approuve depuis le portail ; le validateur de l'organisation ne le peut pas
    Quand la tâche des cachets passe
    Alors un opérateur d'enregistrement voit la demande de cachet de "compta" en attente
    Quand l'administrateur qui a validé "compta" approuve lui-même ce cachet comme opérateur
    Alors la réponse a le statut 403
    Quand un opérateur d'enregistrement approuve depuis le portail le cachet de "compta"
    Alors la réponse a le statut 204
    Quand un opérateur d'enregistrement approuve depuis le portail le cachet de "compta"
    Alors la réponse a le statut 409
    Quand la tâche des cachets passe
    Alors le cachet de l'organisation de "compta" est à l'étape "emis"
    Et une empreinte signée pour l'organisation de "compta" porte son propre cachet, vérifiable avec le document

  @VS-172 @VS-156
  Scénario: Le détail d'une demande dit, avant le clic, qui peut la décider (console, écran « Demandes »)
    Quand la tâche des cachets passe
    Alors le détail de la demande de cachet de "compta" dit à son validateur qu'il ne peut pas décider : "meme-personne"
    Et le détail de la demande de cachet de "compta" dit à un opérateur distinct qu'il peut décider, clé dans le module
    Et le détail d'une demande de cachet inconnue est introuvable

  Scénario: Un refus depuis le portail exige un motif de l'autorité d'enregistrement
    Quand la tâche des cachets passe
    Et un opérateur d'enregistrement refuse depuis le portail le cachet de "compta" pour le motif "motif-invente"
    Alors la réponse a le statut 422
    Quand un opérateur d'enregistrement refuse depuis le portail le cachet de "compta" pour le premier motif proposé
    Alors la réponse a le statut 204
    Quand la tâche des cachets passe
    Alors le cachet de l'organisation de "compta" est à l'étape "refuse"
    Et une alerte « refus » des cachets a été levée
