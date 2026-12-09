# language: fr
@serveur @enveloppe
Fonctionnalité: Envoi, annulation et consultation d'une enveloppe
  L'application qui a créé l'enveloppe l'envoie, l'annule et la consulte ; la machine d'états refuse les transitions
  interdites, et l'enveloppe reste invisible des autres applications et des autres organisations.
  Cas d'usage : PiloterEnveloppe.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes

  @VS-024 @VS-070
  Scénario: L'envoi d'une enveloppe avec document invite le premier signataire et lui pose une zone de signature
    Étant donné "RH" a envoyé une enveloppe à signer par "Carole", sans champ placé
    Alors l'enveloppe est au statut "envoyee"
    Et chaque signataire de l'enveloppe a exactement une zone de signature
    Et le journal de l'enveloppe relate dans l'ordre "enveloppe-creee, signataires-definis, document-depose, zones-signature-par-defaut, enveloppe-envoyee"
    Et la boîte d'envoi des webhooks de l'enveloppe contient exactement "envelope.sent"
    Et "Carole" est invité à signer à son tour

  @VS-024
  Scénario: Une enveloppe en mode document ne part pas sans document retenu
    Étant donné "RH" a créé une enveloppe en mode "document"
    Et "RH" a désigné les signataires de l'enveloppe "Alice" dans cet ordre
    Quand "RH" envoie l'enveloppe
    Alors l'API des enveloppes refuse avec le motif "document-requis"
    Et l'enveloppe est au statut "brouillon"

  @VS-025
  Scénario: L'annulation invalide le lien de dépôt, publie l'événement et ne se répète pas
    Étant donné "RH" a créé une enveloppe en mode "document"
    Et "RH" demande une URL de dépôt de document pour l'enveloppe
    Quand "RH" annule l'enveloppe
    Alors la réponse a le statut 200
    Et l'enveloppe est au statut "annulee"
    Quand un PDF est téléversé à l'URL de dépôt du document
    Alors l'API des enveloppes refuse avec le motif "depot-invalide"
    Quand "RH" annule l'enveloppe
    Alors l'API des enveloppes refuse avec le motif "transition-enveloppe-interdite"
    Quand "RH" demande une URL de dépôt de document pour l'enveloppe
    Alors l'API des enveloppes refuse avec le motif "transition-enveloppe-interdite"
    Et la boîte d'envoi des webhooks de l'enveloppe contient exactement "envelope.cancelled"

  @VS-024
  Scénario: Une autre application, même de la même organisation, ne voit ni ne pilote l'enveloppe
    Étant donné "RH" a créé une enveloppe en mode "empreinte"
    Et "Voisine", une application de "Clinique A" qui gère des enveloppes
    Et "Intrus", une application de "Clinique B" qui gère des enveloppes
    Quand "Voisine" consulte l'enveloppe
    Alors l'API des enveloppes refuse avec le motif "enveloppe-introuvable"
    Quand "Voisine" annule l'enveloppe
    Alors l'API des enveloppes refuse avec le motif "enveloppe-introuvable"
    Quand "Intrus" consulte l'enveloppe
    Alors la réponse a le statut 404
    Et l'enveloppe est au statut "brouillon"

  @VS-024
  Scénario: Un jeton d'utilisateur qui porte une portée d'application n'agit pas comme une application
    Étant donné "RH" a créé une enveloppe en mode "empreinte"
    Et "Jeton", un jeton d'utilisateur de "Clinique A" qui porte la portée d'enveloppe "enveloppes-lire" sans être une application
    Quand "Jeton" consulte l'enveloppe
    Alors l'API des enveloppes refuse avec le motif "application-requise"

  @VS-024
  Scénario: Une application sans la portée de lecture ne consulte pas l'enveloppe
    Étant donné "RH" a créé une enveloppe en mode "empreinte"
    Et "Écriture", une application de "Clinique A" qui n'a que la portée d'enveloppe "enveloppes-creer"
    Quand "Écriture" consulte l'enveloppe
    Alors la réponse a le statut 403

  @VS-064
  Scénario: Au portail, l'auditeur lit les enveloppes de son organisation sans jamais les piloter
    Étant donné "Paule", utilisateur des enveloppes de "Clinique A" au rôle "preparateur"
    Et "Marc", utilisateur des enveloppes de "Clinique A" au rôle "auditeur"
    Et "Ada", utilisateur des enveloppes de "Clinique A" au rôle "administrateur-organisation"
    Et "Bob", utilisateur des enveloppes de "Clinique B" au rôle "auditeur"
    Et "Paule" a créé une enveloppe en mode "empreinte"
    Quand "Marc" consulte l'enveloppe
    Alors la réponse a le statut 200
    Quand "Marc" envoie l'enveloppe
    Alors la réponse a le statut 403
    Quand "Marc" annule l'enveloppe
    Alors la réponse a le statut 403
    Quand "Ada" consulte l'enveloppe
    Alors la réponse a le statut 403
    Quand "Bob" consulte l'enveloppe
    Alors la réponse a le statut 404
    Quand "RH" consulte l'enveloppe
    Alors la réponse a le statut 404

  @VS-064
  Scénario: Le préparateur envoie depuis le portail ; un autre préparateur de l'organisation voit l'enveloppe
    Étant donné "Paule", utilisateur des enveloppes de "Clinique A" au rôle "preparateur"
    Et "Pierre", utilisateur des enveloppes de "Clinique A" au rôle "preparateur"
    Et "Paule" a créé une enveloppe en mode "empreinte"
    Et "Paule" a désigné les signataires de l'enveloppe "Zoé" dans cet ordre
    Quand "Paule" envoie l'enveloppe
    Alors la réponse a le statut 200
    Et "Zoé" est invité à signer à son tour
    Quand "Pierre" consulte l'enveloppe
    Alors la réponse a le statut 200

  @VS-024
  Scénario: Une enveloppe inconnue est introuvable
    Quand "RH" consulte une enveloppe qui n'existe pas
    Alors la réponse a le statut 404
