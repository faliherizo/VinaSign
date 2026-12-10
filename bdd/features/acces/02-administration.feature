# language: fr
@VINASIGN
Fonctionnalité: Accès — organisations, utilisateurs du portail et applications
  L'administration de la plateforme crée les organisations ; leurs administrateurs, authentifiés par le fournisseur
  d'identité avec MFA, gèrent leurs utilisateurs et leurs applications clientes.

  @VS-010 @VS-014
  Scénario: Organisation, administrateur invité, rôles et MFA, suspension et réactivation
    Quand j'exécute le cas "organisations.cycle"
    Alors la plateforme se comporte comme attendu

  @VS-011 @VS-013
  Scénario: Application cliente enregistrée, rotation de ses clés et révocation immédiate
    Quand j'exécute le cas "applications.cycle"
    Alors la plateforme se comporte comme attendu

  @VS-122
  Scénario: Les étapes d'une inscription en libre-service exigent le jeton reçu par courriel
    Étant donné que j'agis en tant que "visiteur"
    Quand j'exécute le cas "organisation.inscription"
    Alors la plateforme se comporte comme attendu

  @VS-122
  Scénario: Le formulaire d'inscription est accessible à toutes les largeurs
    Quand j'ouvre l'écran "Portail — inscription"
    Alors l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-014 @VS-121
  Scénario: L'écran de connexion du portail est accessible à toutes les largeurs
    Quand j'ouvre l'écran "Portail — connexion"
    Alors l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-014 @VS-121
  Scénario: Un compte sans le rôle requis est informé à l'écran de connexion, accessible à toutes les largeurs
    Quand j'ouvre l'écran "Portail — connexion (rôle manquant)"
    Alors je vois "n'a pas le rôle requis"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-121 @VS-053
  Scénario: L'administrateur de l'organisation consulte sa facturation, accessible à toutes les largeurs
    Quand j'exécute le cas "portail.preparateur"
    Alors la plateforme se comporte comme attendu
    Quand je me connecte au portail avec MFA en tant que "admin-sig-${unique}@exemple.ca"
    Et je clique sur "Facturation"
    Alors je vois "Facturation"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-123
  Scénario: L'administrateur définit la marque de son organisation ; contraste calculé, écran accessible dans chaque état
    Quand j'exécute le cas "portail.preparateur"
    Alors la plateforme se comporte comme attendu
    Quand je me connecte au portail avec MFA en tant que "admin-sig-${unique}@exemple.ca"
    Et je clique sur "^Marque$"
    Alors je vois "Marque de l'organisation"
    Quand je saisis "#ffff00" dans le champ "Couleur des actions"
    Et je clique sur "Enregistrer la marque"
    Alors je vois "Contraste avec le texte blanc insuffisant"
    Et je vois "corrigez les champs signalés"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je saisis "Clinique BDD" dans le champ "Nom affiché"
    Et je saisis "#14532d" dans le champ "Couleur des actions"
    Et je clique sur "Enregistrer la marque"
    Alors je vois "Marque enregistrée"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-133
  Scénario: L'administrateur désigne la clé de son organisation ; refus expliqués, écran accessible dans chaque état
    Quand j'exécute le cas "portail.preparateur"
    Alors la plateforme se comporte comme attendu
    Quand je me connecte au portail avec MFA en tant que "admin-sig-${unique}@exemple.ca"
    Et je clique sur "^Clé de l'organisation$"
    Alors je vois "Aucune clé n'est retenue"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je clique sur "Retenir une clé"
    Alors je vois "corrigez les champs signalés"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je choisis "Coffre de la plateforme VinaSign" dans la liste "Coffre de la clé de l'organisation"
    Et je saisis "cle-inconnue" dans le champ "Adresse de la clé"
    Et je clique sur "Retenir une clé"
    Alors je vois "VinaSign n'a pas pu utiliser cette clé"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
