# language: fr
@confiance @autorite @VS-174
Fonctionnalité: Recherche d'un certificat par son numéro de série
  L'officier de sécurité retrouve un certificat par le numéro lu sur le certificat, en majuscules ou avec « : » ; la
  console donne l'AC, le profil, la validité, l'état et le titulaire issu de la demande d'enregistrement.
  Cas d'usage : RechercherCertificat.

  Scénario: Un certificat issu d'une demande approuvée est retrouvé avec son titulaire
    Étant donné un cachet "CN=Cachet BDD Console, O=Clinique BDD, C=CA" demandé par "op-bdd-a" et approuvé par "op-bdd-b"
    Quand la console cherche ce certificat par son numéro en majuscules séparé par deux-points
    Alors la console trouve ce certificat à l'état "valide" pour le titulaire "CN=Cachet BDD Console, O=Clinique BDD, C=CA"

  Scénario: Un numéro inconnu ou mal formé est refusé avec un code stable
    Quand la console cherche le certificat "7f:ff:ff:ff:ff:ff:ff:fd"
    Alors la console reçoit le statut 404 et le code "introuvable"
    Quand la console cherche le certificat "pas-un-numero"
    Alors la console reçoit le statut 400 et le code "parametres-invalides"
