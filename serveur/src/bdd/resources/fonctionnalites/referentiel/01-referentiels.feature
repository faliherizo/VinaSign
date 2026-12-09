# language: fr
@serveur @referentiel @VS-R01
Fonctionnalité: Référentiels, listes métier dynamiques
  Toute liste métier vient de la base : une valeur ajoutée y apparaît sans redéploiement, dans la langue demandée.
  Cas d'usage : ListerReferentiels, ConsulterReferentiel, ExigerValeurReferentiel.

  Scénario: Chaque référentiel annoncé est consultable et a des valeurs libellées
    Quand on liste les référentiels
    Alors chaque référentiel annoncé est consultable avec autant de valeurs libellées qu'annoncé

  Scénario: Une valeur ajoutée en base apparaît sans redéploiement, à son rang
    Étant donné un référentiel "dynamique" avec la valeur "premiere" au rang 1
    Quand la valeur "ajoutee" est ajoutée en base au rang 0
    Alors le référentiel liste "ajoutee" puis "premiere"

  Scénario: Une valeur retirée disparaît de la liste
    Étant donné un référentiel "retrait" avec la valeur "premiere" au rang 1
    Et la valeur "ephemere" est ajoutée en base au rang 2
    Quand la valeur "ephemere" est retirée de la base
    Alors le référentiel liste seulement "premiere"

  Plan du scénario: La langue vient du paramètre, puis du navigateur, puis de la configuration
    Étant donné un référentiel "langues" avec la valeur "v" au rang 1
    Quand on consulte ce référentiel avec la langue "<parametre>" et l'en-tête Accept-Language "<entete>"
    Alors le libellé du référentiel commence par "<prefixe>"

    Exemples:
      | parametre | entete                             | prefixe |
      | en        | fr                                 | Kind    |
      |           | en-CA                              | Kind    |
      |           | en-US,en;q=0.9,fr-CA;q=0.8,fr;q=0.7 | Kind    |
      |           | fr-CA,fr;q=0.9,en-US;q=0.8         | Type    |
      |           | *                                  | Type    |
      |           | fr;q=x,,                           | Type    |

  Scénario: Un référentiel inconnu rend 404
    Quand on consulte le référentiel "inexistant-bdd"
    Alors la réponse a le statut 404
