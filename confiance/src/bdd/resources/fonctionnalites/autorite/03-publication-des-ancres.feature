# language: fr
@VS-175 @autorite
Fonctionnalité: Publication des ancres Vina
  En tant que vérificateur,
  je veux trouver les certificats, les CRL, les empreintes et les politiques des AC Vina à des adresses stables
  afin de construire et contrôler un chemin de certification sans rien demander à Vina.

  Scénario: Le chemin d'un certificat émis se reconstruit par ses seules adresses publiées
    Étant donné un certificat de TSA émis par l'AC "signatures" en ligne
    Quand un vérificateur suit l'adresse AIA de ce certificat
    Et il télécharge la racine Vina publiée
    Alors l'empreinte de la racine téléchargée est celle que Vina publie
    Et le chemin du certificat jusqu'à cette racine est valide

  Scénario: Les politiques publiées sont servies en PDF
    Quand un vérificateur télécharge la politique "pc"
    Alors il reçoit un document PDF

  Scénario: L'inventaire des politiques annonce la version de chaque document avant son téléchargement
    Quand un vérificateur consulte l'inventaire des politiques publiées
    Alors la politique "pc" y figure avec sa version et l'empreinte du PDF servi
