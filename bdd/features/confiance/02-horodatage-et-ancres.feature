# language: fr
@VINASIGN
Fonctionnalité: Confiance — horodatage des applications et ancres de confiance publiques
  L'administrateur de l'organisation suit les jetons RFC 3161 que ses applications obtiennent de VinaSign Time : le
  mois, le quota inclus, la consommation par application et l'appel à intégrer. Tout destinataire, sans compte, trouve
  les ancres de confiance de l'ICP Vina : certificats d'AC et empreintes, listes de révocation, politiques, et la marche
  à suivre pour installer la racine dans Adobe Reader. Sur une plateforme sans services de confiance reliés, la page le
  dit. Les contenus sont éprouvés par les scénarios serveur « signature/04-horodatage-des-applications » et
  « confiance/04-ancres-de-confiance » ; ici, les écrans.

  @VS-175
  Scénario: La page publique des ancres de confiance est accessible à toutes les largeurs
    Quand j'ouvre l'écran "Portail — ancres de confiance"
    Alors je vois "Ancres de confiance VinaSign"
    Et je vois "Certificats, listes de révocation et politiques"
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-175
  Scénario: La navigation publique mène aux ancres de confiance, comme à la vérification d'un document
    Quand j'ouvre l'écran "Portail — vérification publique"
    Et je clique sur "Ancres de confiance"
    Alors je vois "Ancres de confiance VinaSign"
    Et je vois le lien "Vérifier un document"

  @VS-175
  Scénario: Sur téléphone, la page des ancres reste accessible sans défilement latéral
    Étant donné j'utilise un téléphone
    Quand j'ouvre l'écran "Portail — ancres de confiance"
    Alors je vois "Ancres de confiance VinaSign"
    Et l'écran est accessible, sans débordement ni superposition

  @VS-165
  Scénario: L'administrateur de l'organisation suit l'horodatage de ses applications, écran accessible à toutes les largeurs
    Quand j'exécute le cas "portail.preparateur"
    Alors la plateforme se comporte comme attendu
    Quand je me connecte au portail avec MFA en tant que "admin-sig-${unique}@exemple.ca"
    Et je clique sur "Horodatage"
    Alors je vois "Jetons émis"
    Et je vois "Portée requise"
    Et je vois "POST /api/v1/timestamps"
    Et je vois "Aucune application n'a fait horodater de document ce mois-ci."
    Et l'écran est accessible à 390, 768, 1280 et 1680 px de large

  @VS-165
  Scénario: Sans le rôle d'administrateur, l'écran d'horodatage n'est pas offert
    Étant donné "operateur" est un utilisateur de la plateforme avec le rôle "operateur-enregistrement"
    Quand je me connecte au portail avec MFA en tant que "${operateur}"
    Alors je ne vois pas le lien "Horodatage"
