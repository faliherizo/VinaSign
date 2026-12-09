# language: fr
@serveur @enveloppe @VS-063
Fonctionnalité: Placement des champs par ancres textuelles
  L'intégrateur écrit dans son document des ancres comme {{signature:1}} ; VinaSign y place un champ, à chaque
  occurrence, pour le signataire du rang indiqué.
  Cas d'usage : PlacerParAncres.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a créé une enveloppe en mode "document"
    Et "RH" a désigné les signataires de l'enveloppe "Alice, Bruno" dans cet ordre

  Scénario: Sans document, aucune ancre ne se place
    Quand "RH" place par l'ancre "{{signature:1}}" un champ "signature" pour le signataire d'ordre 1
    Alors l'API des enveloppes refuse avec le motif "document-absent"

  Scénario: Un champ est placé à chaque occurrence de l'ancre, pour le signataire du rang
    Étant donné "RH" a déposé et confirmé un document dont les pages portent les textes :
      | Lu et approuvé {{signature:1}} |
      | {{signature:1}}                |
    Quand "RH" place par l'ancre "{{signature:1}}" un champ "signature" pour le signataire d'ordre 1
    Alors un champ est placé à chaque page qui porte l'ancre, pour "Alice"

  Scénario: Une ancre absente du document est refusée, et le message la nomme
    Étant donné "RH" a déposé et confirmé un document dont les pages portent les textes :
      | Lu et approuvé {{signature:1}} |
    Quand "RH" place par l'ancre "{{date:2}}" un champ "date" pour le signataire d'ordre 2
    Alors l'API des enveloppes refuse avec le motif "ancre-absente"
    Et le refus de l'API des enveloppes nomme "{{date:2}}"

  Scénario: Une ancre doit viser le rang d'un signataire et ne contient pas de blanc
    Étant donné "RH" a déposé et confirmé un document dont les pages portent les textes :
      | Lu et approuvé {{signature:1}} |
    Quand "RH" place par l'ancre "{{signature:1}}" un champ "signature" pour le signataire d'ordre 3
    Alors l'API des enveloppes refuse avec le motif "ordre-ancre"
    Quand "RH" place par l'ancre "{{a b}}" un champ "signature" pour le signataire d'ordre 1
    Alors la réponse a le statut 400
