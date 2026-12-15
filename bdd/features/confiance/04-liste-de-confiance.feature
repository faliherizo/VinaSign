# language: fr
@VINASIGN
Fonctionnalité: Confiance — liste de confiance tenue à l'écran par la plateforme
  L'administrateur de la plateforme, authentifié avec MFA, décide des autorités auxquelles la vérification publique fait
  confiance. Il compare l'empreinte calculée par l'écran à celle remise par l'autorité avant de l'ajouter, et motive
  chaque ajout et chaque retrait. C'est cette décision qui fait passer le verdict d'un document de « hors de la liste »
  à « valide », pour les documents scellés ici comme pour ceux d'une application cliente.

  @VS-190
  Scénario: Une ancre est ajoutée après comparaison de son empreinte, puis retirée avec un motif
    Étant donné "plateforme" est un utilisateur de la plateforme avec le rôle "administrateur-plateforme"
    Et "ac" est le certificat d'une nouvelle autorité de certification
    Quand je me connecte au portail avec MFA en tant que "${plateforme}"
    Alors je vois "Liste de confiance de la plateforme"
    Et je vois le bouton "Ajouter à la liste"
    Quand je clique sur "Ajouter à la liste"
    Alors je vois "Choisissez le fichier du certificat de l'autorité."
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je joins le certificat "ac" dans le champ "Certificat de l'autorité"
    Alors je vois l'empreinte de "ac" à comparer
    Quand je choisis "Nouvelle AC" dans la liste "Motif de l'ajout"
    Et je clique sur "Ajouter à la liste"
    Alors je vois "Comparez l'empreinte, puis cochez cette case."
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je coche "J'ai comparé cette empreinte"
    Et je clique sur "Ajouter à la liste"
    Alors je vois "Ancre ajoutée"
    Et "ac" est parmi les ancres en vigueur
    Quand j'ouvre le retrait de l'ancre "ac"
    Alors l'écran est accessible à 390, 768, 1280 et 1680 px de large
    Quand je choisis "Ajout erroné" dans la liste "Motif du retrait"
    Et je clique sur "Confirmer le retrait"
    Alors je vois "Ancre retirée"
    Et "ac" n'est plus parmi les ancres en vigueur

  @VS-190
  Scénario: Sans MFA, le rôle n'est pas accordé et l'écran reste fermé
    Étant donné "plateforme" est un utilisateur de la plateforme avec le rôle "administrateur-plateforme"
    Quand je me connecte au portail en tant que "${plateforme}"
    Alors je ne vois pas le lien "Liste de confiance"

  @VS-190 @VS-191
  Scénario: L'autorité du cachet mise sur la liste, le même document passe de « hors de la liste » à « valide »
    Étant donné "ac" est le certificat de l'autorité du bac à sable, absente de la liste de confiance
    Et "plateforme" est un utilisateur de la plateforme avec le rôle "administrateur-plateforme"
    Quand j'exécute le cas "signature.manuscrite-preparation"
    Et j'ouvre l'écran "Signataire — signature manuscrite"
    Et je coche "J'ai lu et j'accepte"
    Et je clique sur "Continuer"
    Et je saisis "${aujourdhui}" dans le champ "Date de signature"
    Et je coche "J'approuve les conditions"
    Et je clique sur "Dessiner"
    Et je dessine ma signature dans le "Cadre de signature"
    Et je clique sur "Signer le document"
    Alors je vois "Merci, votre signature est enregistrée."
    Quand j'exécute le cas "signature.manuscrite-tour-suivant"
    Et j'ouvre l'écran "Signataire — signature manuscrite"
    Et je coche "J'ai lu et j'accepte"
    Et je clique sur "Continuer"
    Et je clique sur "Dessiner"
    Et je dessine ma signature dans le "Cadre de signature"
    Et je clique sur "Signer le document"
    Alors je vois "Merci, votre signature est enregistrée."
    Quand j'exécute le cas "signature.manuscrite-verification"
    Alors la plateforme se comporte comme attendu
    Quand j'ouvre l'écran "Portail — vérification publique"
    Et je joins le document "final" conservé dans le champ "Choisir un fichier PDF"
    Alors je vois "Le document est intact, mais une signature ne remonte pas à une ancre de confiance VinaSign."
    Quand je me connecte au portail avec MFA en tant que "${plateforme}"
    Et je joins le certificat "ac" dans le champ "Certificat de l'autorité"
    Alors je vois l'empreinte de "ac" à comparer
    Quand je coche "J'ai comparé cette empreinte"
    Et je choisis "Nouvelle AC" dans la liste "Motif de l'ajout"
    Et je clique sur "Ajouter à la liste"
    Alors je vois "Ancre ajoutée"
    Quand je clique sur "Vérifier un document"
    Et je joins le document "final" conservé dans le champ "Choisir un fichier PDF"
    Alors je vois "Les signatures sont valides et le document n'a pas été modifié depuis."
    Quand je clique sur "Liste de confiance"
    Et j'ouvre le retrait de l'ancre "ac"
    Et je choisis "Ajout erroné" dans la liste "Motif du retrait"
    Et je clique sur "Confirmer le retrait"
    Alors je vois "Ancre retirée"
