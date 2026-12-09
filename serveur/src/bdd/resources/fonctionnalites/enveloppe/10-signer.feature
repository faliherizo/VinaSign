# language: fr
@serveur @enveloppe
Fonctionnalité: Le signataire lit, remplit et signe, ou refuse
  Par le lien de son invitation, le signataire lit le document, remplit ses seuls champs, consent puis signe en dessinant
  ou en tapant son nom ; le suivant n'est invité qu'ensuite. Un refus termine l'enveloppe.
  Cas d'usage : AgirCommeSignataire.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a envoyé une enveloppe à signer par "Alice" puis "Bruno", avec leurs champs

  @VS-040 @VS-041 @VS-050 @VS-051 @VS-052
  Scénario: Chacun signe à son tour, après avoir consenti
    Quand "Alice" ouvre le lien de son invitation à signer
    Et "Alice" lit le document à signer
    Alors le document lu par le signataire est celui que l'application a déposé
    Et "Alice" ne voit que ses champs, dont "Titre du poste"
    Et "Bruno" n'est pas invité à signer
    Quand "Alice" consent à signer électroniquement
    Et "Alice" signe en dessinant et en remplissant ses champs
    Alors la réponse a le statut 204
    Et "Bruno" est invité à signer à son tour
    Et le lien d'invitation de "Alice" ne s'ouvre plus
    Quand "Bruno" ouvre le lien de son invitation à signer
    Et "Bruno" consent à signer électroniquement
    Et "Bruno" signe en tapant son nom et en remplissant ses champs
    Alors la réponse a le statut 204
    Et tous les signataires de l'enveloppe ont signé
    Et les signatures de l'enveloppe sont consignées dans l'ordre comme "dessin, saisie"
    Et le journal de l'enveloppe relate "signatures-recueillies"
    Et la boîte d'envoi des webhooks de l'enveloppe contient exactement "envelope.sent, signer.signed, signer.signed"

  @VS-041
  Scénario: Sans consentement, la signature est refusée
    Quand "Alice" ouvre le lien de son invitation à signer
    Et "Alice" signe en dessinant et en remplissant ses champs
    Alors la réponse a le statut 403
    Et l'API des enveloppes refuse avec le motif "consentement-requis"

  @VS-052
  Scénario: Un champ obligatoire laissé vide bloque la signature, et le message le nomme
    Quand "Alice" ouvre le lien de son invitation à signer
    Et "Alice" consent à signer électroniquement
    Et "Alice" signe en laissant vide le champ "Titre du poste"
    Alors la réponse a le statut 422
    Et le refus de l'API des enveloppes nomme "Titre du poste"
    Et "Bruno" n'est pas invité à signer

  @VS-051
  Plan du scénario: Une signature mal formée est refusée
    Quand "Alice" ouvre le lien de son invitation à signer
    Et "Alice" consent à signer électroniquement
    Et "Alice" soumet une signature mal formée : "<defaut>"
    Alors l'API des enveloppes refuse avec le motif "<motif>"

    Exemples:
      | defaut                     | motif             |
      | ni dessin ni nom           | signature-requise |
      | dessin et nom à la fois    | signature-requise |
      | image qui n'est pas un PNG | signature-image   |
      | valeur d'un champ étranger | champ-etranger    |

  @VS-045
  Scénario: Un refus termine l'enveloppe sans inviter la suite
    Quand "Alice" ouvre le lien de son invitation à signer
    Et "Alice" refuse de signer, pour un motif du référentiel
    Alors la réponse a le statut 204
    Et l'enveloppe est au statut "refusee"
    Et la boîte d'envoi des webhooks de l'enveloppe contient exactement "envelope.sent, signer.declined"
    Et "Bruno" n'est pas invité à signer
    Et le lien d'invitation de "Alice" ne s'ouvre plus

  @VS-040
  Scénario: Sans session de signataire, rien n'est lisible
    Quand on demande le document à signer sans session de signataire
    Alors la réponse a le statut 401
