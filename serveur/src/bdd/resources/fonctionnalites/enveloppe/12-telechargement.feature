# language: fr
@serveur @enveloppe @VS-022
Fonctionnalité: Téléchargement d'une version du document
  L'application télécharge une version du document de son enveloppe (original, final) ; les octets stockés sont
  revérifiés contre leur empreinte avant d'être rendus.
  Cas d'usage : TelechargerDocument.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a créé une enveloppe en mode "document"
    Et "RH" a déposé et confirmé un PDF de 2 pages dans l'enveloppe

  Scénario: L'original téléchargé est exactement le fichier déposé
    Quand "RH" télécharge la version "original" du document
    Alors le document téléchargé est, à l'octet près, le fichier déposé

  Scénario: Une version qui n'existe pas encore est introuvable
    Quand "RH" télécharge la version "final" du document
    Alors la réponse a le statut 404
    Et l'API des enveloppes refuse avec le motif "version-introuvable"

  Scénario: Une autre organisation ne télécharge pas le document
    Étant donné "Intrus", une application de "Clinique B" qui gère des enveloppes
    Quand "Intrus" télécharge la version "original" du document
    Alors la réponse a le statut 404

  Scénario: Sans la portée de téléchargement, le document n'est pas rendu
    Étant donné "Lecture", une application de "Clinique A" qui n'a que la portée d'enveloppe "enveloppes-lire"
    Quand "Lecture" télécharge la version "original" du document
    Alors la réponse a le statut 403

  Scénario: Un document altéré dans le stockage, hors de VinaSign, n'est jamais rendu
    Étant donné le document original de l'enveloppe est altéré dans le stockage
    Quand "RH" tente de télécharger la version "original" du document
    Alors aucun document n'est rendu
