# language: fr
@VINASIGN
Fonctionnalité: Confiance — écrans du portail : demandes de cachet et fournisseur de confiance
  L'opérateur d'enregistrement de la plateforme, authentifié avec MFA, voit les cachets d'organisation demandés à l'AC
  Vina et les approuve ou les refuse avec un motif de l'autorité d'enregistrement. Sur une plateforme sans services de
  confiance, l'écran le dit. Le parcours complet (dépôt, décision, émission, signature) est éprouvé par le scénario
  serveur « confiance/01-cachet-organisation ».

  @VS-171 @VS-172
  Scénario: L'opérateur d'enregistrement ouvre ses demandes de cachet, accessibles à toutes les largeurs
    Étant donné "operateur" est un utilisateur de la plateforme avec le rôle "operateur-enregistrement"
    Quand je me connecte au portail avec MFA en tant que "${operateur}"
    Alors je vois "Demandes de cachet"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-171 @VS-172
  Scénario: Sans MFA, le rôle d'opérateur n'est pas accordé et l'écran reste fermé
    Étant donné "operateur" est un utilisateur de la plateforme avec le rôle "operateur-enregistrement"
    Quand je me connecte au portail en tant que "${operateur}"
    Alors je ne vois pas le lien "Demandes de cachet"

  @VS-157
  Scénario: L'administrateur de l'organisation choisit son fournisseur de confiance, écran accessible à toutes les largeurs
    Quand j'exécute le cas "portail.preparateur"
    Alors la plateforme se comporte comme attendu
    Quand je me connecte au portail avec MFA en tant que "admin-sig-${unique}@exemple.ca"
    Et je clique sur "Fournisseur de confiance"
    Alors je vois "Fournisseur en vigueur"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
