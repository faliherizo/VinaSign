# language: fr
@serveur @enveloppe @VS-023
Fonctionnalité: Signataires d'une enveloppe
  Le préparateur désigne les signataires, leur ordre (séquentiel, ou parallèle à rang égal), leur langue et leur type ;
  chaque type exige ses coordonnées, et la liste se fige à l'envoi.
  Cas d'usage : DefinirSignataires.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a créé une enveloppe en mode "empreinte"

  Scénario: L'ordre décide qui agit d'abord ; les signataires d'un même rang agissent ensuite en parallèle
    Quand "RH" désigne les signataires de l'enveloppe :
      | nom   | ordre |
      | Alice | 1     |
      | Bruno | 2     |
      | Chloé | 2     |
    Alors la réponse a le statut 200
    Quand "RH" envoie l'enveloppe
    Alors la réponse a le statut 200
    Et seul "Alice" peut agir parmi les signataires de l'enveloppe
    Et la vue de l'enveloppe ne révèle aucun courriel de signataire
    Et le journal de l'enveloppe relate dans l'ordre "enveloppe-creee, signataires-definis, enveloppe-envoyee"

  Scénario: Les signataires ne changent plus après l'envoi
    Étant donné "RH" a désigné les signataires de l'enveloppe "Alice" dans cet ordre
    Et "RH" a envoyé l'enveloppe
    Quand "RH" désigne les signataires de l'enveloppe :
      | nom | ordre |
      | Zoé | 1     |
    Alors la réponse a le statut 409

  Plan du scénario: Chaque type de signataire exige ses coordonnées
    Quand "RH" désigne un signataire d'un type qui exige "<exigence>" sans le fournir
    Alors la réponse a le statut 422
    Et l'API des enveloppes refuse avec le motif "<motif>"
    Quand "RH" désigne un signataire d'un type qui exige "<exigence>" en le fournissant
    Alors la réponse a le statut 200

    Exemples:
      | exigence          | motif                |
      | exigeCourriel     | courriel-requis      |
      | exigeSujetExterne | sujet-externe-requis |

  Scénario: Une langue absente du référentiel est refusée
    Quand "RH" désigne un signataire dans une langue absente du référentiel
    Alors la réponse a le statut 422
    Et l'API des enveloppes refuse avec le motif "valeur-referentiel-inconnue"

  Scénario: Une enveloppe sans aucun signataire est refusée
    Quand "RH" désigne une liste vide de signataires
    Alors la réponse a le statut 400

  Scénario: Une application d'une autre organisation ne désigne pas les signataires
    Étant donné "Intrus", une application de "Clinique B" qui gère des enveloppes
    Quand "Intrus" désigne les signataires de l'enveloppe :
      | nom   | ordre |
      | Alice | 1     |
    Alors la réponse a le statut 404
