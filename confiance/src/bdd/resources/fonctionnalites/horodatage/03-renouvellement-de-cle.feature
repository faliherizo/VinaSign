# language: fr
@confiance @VS-162
Fonctionnalité: Certificat de TSA maîtrisé et renouvellement de clé
  Chaque unité d'horodatage a sa clé et son certificat au profil ETSI EN 319 422. Sa clé ne signe que pendant une période
  d'usage plus courte que la validité du certificat. Une nouvelle unité, déclarée avant la fin d'usage de l'ancienne,
  prend le relais sans interruption : chaque jeton émis reste vérifiable.

  Contexte:
    Étant donné une ancienne unité d'horodatage qui signe de -2 h à -30 min et une nouvelle qui signe de -1 h à +30 min

  Scénario: Avant, pendant et après le chevauchement, chaque jeton est vérifiable
    Quand la TSA horodate une demande à -90 min, à -45 min et maintenant
    Alors OpenSSL vérifie chacun des jetons avec la seule AC d'essai
    Et le jeton de -90 min est signé par l'ancienne unité, les deux autres par la nouvelle

  Scénario: Au-delà de toute période d'usage, la TSA ne signe plus
    Quand la TSA traite une demande conforme à +45 min
    Alors la TSA refuse avec le code "systemFailure" faute d'unité en service
