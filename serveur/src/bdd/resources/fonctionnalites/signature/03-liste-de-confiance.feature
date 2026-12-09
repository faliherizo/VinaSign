# language: fr
@serveur @signature @VS-190
Fonctionnalité: Liste de confiance VinaSign
  La vérification ne fait confiance qu'aux ancres de la liste de confiance VinaSign, jamais au magasin de la JVM.
  L'administrateur de la plateforme y ajoute ou en retire une AC ; chaque modification est une version, tracée avec son
  acteur et son motif (référentiel « motif-liste-confiance »).
  Cas d'usage : ConsulterListeDeConfiance, ModifierListeDeConfiance, VerifierDocument.

  Contexte:
    Étant donné un PDF scellé par un cachet émis par une AC qui n'est pas dans la liste de confiance

  Scénario: Un document intègre dont l'AC est absente de la liste n'y figure qu'après l'ajout de cette AC
    Quand un tiers sans compte vérifie ce PDF scellé
    Alors le rapport dit le document intègre mais hors de la liste de confiance
    Quand l'administrateur de la plateforme ajoute cette AC à la liste pour un motif d'ajout
    Alors la réponse a le statut 201
    Quand un tiers sans compte vérifie ce PDF scellé
    Alors le rapport dit le document intègre et sur la liste de confiance

  Scénario: Le retrait d'une AC est tracé et la retire de la liste
    Étant donné cette AC est dans la liste de confiance
    Quand l'administrateur de la plateforme retire cette AC de la liste pour un motif de retrait
    Alors la réponse a le statut 200
    Et l'historique de la liste montre l'ajout puis le retrait de cette AC, par l'administrateur de la plateforme
    Quand un tiers sans compte vérifie ce PDF scellé
    Alors le rapport dit le document intègre mais hors de la liste de confiance

  Scénario: Seule la plateforme tient la liste, et seulement avec un motif de l'opération
    Quand un administrateur d'organisation ajoute cette AC à la liste
    Alors la réponse a le statut 403
    Quand l'administrateur de la plateforme ajoute cette AC à la liste pour un motif de retrait
    Alors la réponse a le statut 422
