# language: fr
@serveur @organisation
Fonctionnalité: Administration des organisations par la plateforme
  L'administrateur de la plateforme crée, consulte, suspend et réactive les organisations, et change leur plan parmi
  ceux du référentiel ; chaque changement est consigné au journal d'audit. Une organisation suspendue perd tout accès.
  Cas d'usage : AdministrerOrganisations.

  @VS-010
  Scénario: L'organisation créée est consultable, active, au plan par défaut
    Quand l'administrateur de la plateforme crée l'organisation "Clinique Lévis"
    Alors la réponse a le statut 201
    Et l'organisation créée a le plan par défaut du référentiel
    Quand l'administrateur de la plateforme consulte l'organisation "Clinique Lévis"
    Alors la réponse a le statut 200
    Et l'organisation "Clinique Lévis" est active, avec sa date de création

  @VS-010
  Scénario: Une organisation suspendue perd tout accès, puis le retrouve à la réactivation
    Étant donné l'administrateur de la plateforme a créé l'organisation "Clinique Lévis"
    Et une application de l'organisation "Clinique Lévis" a obtenu un jeton d'accès
    Quand l'administrateur de la plateforme suspend l'organisation "Clinique Lévis"
    Alors la réponse a le statut 200
    Et l'organisation rendue a le statut "suspendue"
    Et le jeton déjà émis de l'application de "Clinique Lévis" est refusé : organisation suspendue
    Et l'application de "Clinique Lévis" n'obtient aucun nouveau jeton
    Quand l'administrateur de la plateforme réactive l'organisation "Clinique Lévis"
    Alors la réponse a le statut 200
    Et l'application de "Clinique Lévis" retrouve l'accès avec son jeton et en obtient un nouveau

  @VS-010
  Scénario: Chaque changement est consigné au journal d'audit avec son acteur
    Étant donné l'administrateur de la plateforme a créé l'organisation "Organisation auditée"
    Quand l'administrateur de la plateforme suspend l'organisation "Organisation auditée"
    Et l'administrateur de la plateforme réactive l'organisation "Organisation auditée"
    Alors la création, la suspension et la réactivation de "Organisation auditée" sont consignées au journal d'audit, l'administrateur de la plateforme pour acteur

  @VS-010
  Scénario: Seul l'administrateur de la plateforme administre les organisations
    Étant donné l'administrateur de la plateforme a créé l'organisation "Protégée"
    Quand une application cliente tente de créer une organisation
    Alors la réponse a le statut 403
    Quand une application cliente tente de suspendre l'organisation "Protégée"
    Alors la réponse a le statut 403
    Quand un appel anonyme tente de créer une organisation
    Alors la réponse a le statut 401

  @VS-010
  Scénario: Les erreurs d'administration sont typées
    Quand l'administrateur de la plateforme suspend une organisation inconnue
    Alors la réponse a le statut 404
    Et le type de problème rendu est "organisation-introuvable"
    Étant donné l'administrateur de la plateforme a créé l'organisation "Déjà active"
    Quand l'administrateur de la plateforme réactive l'organisation "Déjà active"
    Alors la réponse a le statut 409
    Et le type de problème rendu est "transition-organisation-interdite"
    Quand l'administrateur de la plateforme crée une organisation sans nom
    Alors la réponse a le statut 400
    Quand l'administrateur de la plateforme crée une organisation au nom démesuré
    Alors la réponse a le statut 400

  @VS-015
  Scénario: La plateforme change le plan d'une organisation, parmi ceux du référentiel seulement
    Étant donné l'administrateur de la plateforme a créé l'organisation "Planifiée"
    Quand l'administrateur de la plateforme passe l'organisation "Planifiée" au dernier plan du référentiel
    Alors la réponse a le statut 200
    Et l'organisation rendue est au dernier plan du référentiel
    Quand l'administrateur de la plateforme passe l'organisation "Planifiée" à un plan absent du référentiel
    Alors la réponse a le statut 422
