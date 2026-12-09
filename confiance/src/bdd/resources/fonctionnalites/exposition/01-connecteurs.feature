# language: fr
@confiance @VS-151
Fonctionnalité: Exposition du service de confiance
  Le service a deux connecteurs. L'interne exige un certificat client d'un appelant nommé dans la configuration (la
  plateforme) ; le public ne sert que les routes motivées dans surface-publique-confiance.json.

  Scénario: La plateforme est reconnue par son certificat client
    Quand le client "autorisé" appelle "/interne/v1/appelant" sur le connecteur interne
    Alors la réponse a le statut 200
    Et la réponse contient "plateforme-essai"

  Scénario: Un client signé par la même AC mais absent de la liste est refusé
    Quand le client "non autorisé" appelle "/interne/v1/appelant" sur le connecteur interne
    Alors la réponse a le statut 403

  Scénario: Une AC étrangère ne passe pas la poignée de main TLS
    Quand le client "étranger" appelle "/interne/v1/appelant" sur le connecteur interne
    Alors la connexion est refusée

  Scénario: Le connecteur public cache les routes internes
    Quand un visiteur appelle "/interne/v1/journal" sur le connecteur public
    Alors la réponse a le statut 404

  Scénario: L'état du service est public, sans détail interne
    Quand un visiteur appelle "/sante" sur le connecteur public
    Alors la réponse a le statut 200
    Et la réponse contient "disponible"
