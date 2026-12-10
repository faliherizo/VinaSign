# language: fr
@VINASIGN
Fonctionnalité: Modèles d'enveloppe au portail
  Le préparateur enregistre un modèle (rôles, type de signataire, niveau exigé), puis crée une enveloppe à partir de ce
  modèle en nommant la personne de chaque rôle et en joignant le document. Chaque liste vient des référentiels.

  @VS-062
  Scénario: Le préparateur enregistre un modèle puis s'en sert ; écran accessible dans chaque état
    Quand j'exécute le cas "portail.preparateur"
    Alors la plateforme se comporte comme attendu
    Quand je me connecte au portail en tant que "prep-sig-${unique}@exemple.ca"
    Et je clique sur "^Modèles$"
    Alors je vois "Aucun modèle pour l'instant"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je saisis "Bail ${UNIQUE}" dans le champ "Nom du modèle"
    Et je choisis "Document" dans la liste "Mode de l'enveloppe"
    Et je saisis "locataire" dans le champ "Code du rôle"
    Et je choisis "Invité" dans la liste "Type de signataire"
    Et je choisis "Simple" dans la liste "Niveau d'authentification"
    Et je clique sur "Enregistrer le modèle"
    Alors je vois "Modèle enregistré"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je clique sur "Créer une enveloppe avec Bail ${UNIQUE}"
    Alors l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je saisis "MODELE-${UNIQUE}" dans le champ "Référence"
    Et je saisis "${dansUnMois}" dans le champ "Date limite de signature"
    Et je joins un document PDF dans le champ "Document à signer"
    Et je saisis "Léa Fortin" dans le champ "Nom complet"
    Et je saisis "lea-${unique}@exemple.ca" dans le champ "Courriel"
    Alors l'écran est accessible, sans débordement ni superposition
    Quand je clique sur "Créer l'enveloppe"
    Alors je vois "MODELE-${UNIQUE}"
    Et je vois "Page 1 / 1"
