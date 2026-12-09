# language: fr
@confiance @VS-160
Fonctionnalité: VinaSign Time, horodatage RFC 3161
  La TSA de Vina signe ses jetons par une clé du module PKCS#11, sous la politique de Vina. Toute demande reçoit une
  réponse du protocole : jeton, ou refus motivé par le code d'échec de la RFC.

  Scénario: Un jeton accordé est vérifié par OpenSSL avec la seule AC d'essai
    Étant donné le document "contrat de service"
    Quand un outil de signature demande un jeton SHA-256 au connecteur public
    Alors le jeton est accordé sous la politique de VinaSign Time
    Et OpenSSL vérifie le jeton avec la seule AC d'essai

  Plan du scénario: Une demande non conforme reçoit le refus du protocole
    Quand un outil de signature envoie "<demande>"
    Alors la TSA refuse avec le code "<code>"

    Exemples:
      | demande                              | code                |
      | une demande SHA-1                    | badAlg              |
      | un corps illisible                   | badDataFormat       |
      | une demande sous une autre politique | unacceptedPolicy    |
      | une demande avec extension           | unacceptedExtension |

  Scénario: Au-delà de la tolérance d'horloge, la TSA refuse d'émettre
    Étant donné une horloge mesurée à 150 ms de UTC
    Quand la TSA traite une demande SHA-256 conforme
    Alors la TSA refuse avec le code "timeNotAvailable"

  Scénario: Dans la tolérance d'horloge, la TSA émet
    Étant donné une horloge mesurée à 80 ms de UTC
    Quand la TSA traite une demande SHA-256 conforme
    Alors le jeton est accordé sous la politique de VinaSign Time

  Scénario: Une horloge dont l'écart n'est pas mesuré est refusée hors laboratoire
    Étant donné une horloge dont l'écart à UTC n'est pas mesuré, hors laboratoire
    Quand la TSA traite une demande SHA-256 conforme
    Alors la TSA refuse avec le code "timeNotAvailable"
