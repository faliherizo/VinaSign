# language: fr
@serveur @enveloppe
Fonctionnalité: Champs à remplir par les signataires
  Le préparateur place sur le document les champs de chaque signataire (signature, texte, date…) ; chaque champ vise un
  signataire, une page et un type existants, et les champs se figent à l'envoi.
  Cas d'usage : DefinirChamps.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a créé une enveloppe en mode "document"
    Et "RH" a désigné les signataires de l'enveloppe "Alice, Bruno" dans cet ordre
    Et "RH" a déposé et confirmé un PDF de 2 pages dans l'enveloppe

  @VS-052 @VS-060
  Scénario: Les champs placés sont relus par l'application
    Quand "RH" place les champs de l'enveloppe :
      | signataire | type      | libelle           | page |
      | Alice      | signature | Signature d'Alice | 2    |
      | Alice      | texte     | Titre du poste    | 1    |
      | Bruno      | date      | Date              | 2    |
    Alors la réponse a le statut 200
    Quand "RH" lit les champs de l'enveloppe
    Alors les champs lus de l'enveloppe sont 3, dont 2 pour "Alice"

  @VS-060
  Plan du scénario: Un champ doit viser une page, un signataire et un type existants
    Quand "RH" place un champ d'enveloppe mal formé : "<defaut>"
    Alors la réponse a le statut 422
    Et l'API des enveloppes refuse avec le motif "<motif>"

    Exemples:
      | defaut                    | motif                       |
      | page inexistante          | page-inexistante            |
      | signataire inconnu        | signataire-inconnu          |
      | type absent du référentiel | valeur-referentiel-inconnue |

  @VS-060
  Scénario: Un champ qui déborde de la page est refusé
    Quand "RH" place un champ d'enveloppe mal formé : "hors de la page"
    Alors la réponse a le statut 400

  @VS-052
  Scénario: Les champs se figent à l'envoi
    Étant donné "RH" a envoyé l'enveloppe
    Quand "RH" retire tous les champs de l'enveloppe
    Alors la réponse a le statut 409

  @VS-060
  Scénario: Une autre application ne lit pas les champs, et une enveloppe inconnue n'en a pas
    Étant donné "Voisine", une application de "Clinique A" qui gère des enveloppes
    Quand "Voisine" lit les champs de l'enveloppe
    Alors la réponse a le statut 404
    Quand "RH" lit les champs d'une enveloppe qui n'existe pas
    Alors la réponse a le statut 404
