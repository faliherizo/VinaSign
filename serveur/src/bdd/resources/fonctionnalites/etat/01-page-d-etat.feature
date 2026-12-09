# language: fr
@serveur @etat
Fonctionnalité: Page d'état du service et incidents
  L'administrateur de la plateforme publie un incident ; la page d'état publique en déduit l'impact de chaque composant
  et l'impact global, puis l'historique. Impacts, composants et phases sont des codes de référentiel.
  Cas d'usage : ConsulterEtat, GererIncidents.

  Contexte:
    Étant donné aucun incident n'est publié

  @VS-124
  Scénario: Un incident publié change l'état, puis entre dans l'historique à sa clôture
    Alors la page d'état publique annonce l'état normal pour chacun des composants du référentiel
    Quand l'administrateur de la plateforme ouvre un incident de l'impact le plus grave sur le premier composant
    Alors la réponse a le statut 201
    Et la page d'état annonce l'impact le plus grave, sur ce composant seulement, et l'incident dans chaque langue
    Quand l'administrateur de la plateforme publie une mise à jour à la phase suivante
    Alors la réponse a le statut 200
    Quand l'administrateur de la plateforme publie une mise à jour à la phase de clôture
    Alors l'incident est clos
    Et la page d'état revient à l'état normal et conserve l'historique des 3 communications
    Quand l'administrateur de la plateforme publie une mise à jour à la première phase
    Alors la réponse a le statut 409

  @VS-124
  Scénario: Seule la plateforme publie, et seulement des codes connus
    Quand un administrateur d'organisation ouvre un incident
    Alors la réponse a le statut 403
    Quand un appel anonyme ouvre un incident
    Alors la réponse a le statut 401
    Quand l'administrateur de la plateforme ouvre un incident sur un composant absent du référentiel
    Alors la réponse a le statut 422
    Quand l'administrateur de la plateforme publie une mise à jour d'un incident inconnu
    Alors la réponse a le statut 404
    Quand l'administrateur de la plateforme ouvre un incident sans impact ni composant
    Alors la réponse a le statut 400
