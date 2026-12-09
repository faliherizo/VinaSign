# language: fr
@serveur @enveloppe
Fonctionnalité: Dépôt et contrôle du document
  L'application dépose son document par une URL présignée, éphémère et à usage unique ; à la confirmation, VinaSign le
  convertit au besoin en PDF/A, l'analyse (type, chiffrement, structure, antivirus) et en retient la version originale.
  Cas d'usage : DeposerDocument.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a créé une enveloppe en mode "document"

  @VS-021 @VS-022
  Scénario: Un PDF déposé devient la version originale, avec son empreinte et ses pages
    Quand "RH" dépose un PDF de 2 pages dans l'enveloppe
    Et "RH" confirme le dépôt du document
    Alors la réponse a le statut 200
    Et la version originale du document porte l'empreinte SHA-256 du fichier déposé et 2 pages
    Et l'URL de dépôt du document expirait dans 5 minutes au plus
    Et le journal de l'enveloppe relate "document-depose"
    Quand un PDF est téléversé à l'URL de dépôt du document
    Alors l'API des enveloppes refuse avec le motif "depot-invalide"
    Quand "RH" confirme le dépôt du document
    Alors l'API des enveloppes refuse avec le motif "depot-non-recu"

  @VS-035
  Scénario: Un document Word est converti en PDF/A avant d'être contrôlé
    Quand "RH" dépose un document Word dans l'enveloppe
    Et "RH" confirme le dépôt du document
    Alors la réponse a le statut 200
    Et la version originale du document compte 1 page

  @VS-021
  Plan du scénario: Un document non conforme est refusé explicitement
    Quand "RH" dépose un document "<nature>" dans l'enveloppe
    Et "RH" confirme le dépôt du document
    Alors l'API des enveloppes refuse avec le motif "<motif>"

    Exemples:
      | nature  | motif              |
      | texte   | document-type      |
      | chiffré | document-chiffre   |
      | tronqué | document-structure |
      | infecté | document-infecte   |

  @VS-021
  Scénario: Un document vide est refusé dès le téléversement
    Quand "RH" demande une URL de dépôt de document pour l'enveloppe
    Et un fichier vide est téléversé à l'URL de dépôt du document
    Alors l'API des enveloppes refuse avec le motif "document-taille"

  @VS-021
  Scénario: Une URL de dépôt inventée ou un dépôt jamais demandé sont refusés
    Quand un PDF est téléversé à une URL de dépôt de document inventée
    Alors l'API des enveloppes refuse avec le motif "depot-invalide"
    Quand "RH" confirme un dépôt de document jamais demandé
    Alors l'API des enveloppes refuse avec le motif "depot-non-recu"

  @VS-021
  Scénario: Une enveloppe en mode empreinte ne reçoit aucun document
    Étant donné "RH" a créé une enveloppe en mode "empreinte"
    Quand "RH" demande une URL de dépôt de document pour l'enveloppe
    Alors l'API des enveloppes refuse avec le motif "mode-sans-document"

  @VS-021
  Scénario: Une application d'une autre organisation ne dépose pas dans l'enveloppe
    Étant donné "Intrus", une application de "Clinique B" qui gère des enveloppes
    Quand "Intrus" demande une URL de dépôt de document pour l'enveloppe
    Alors la réponse a le statut 404
