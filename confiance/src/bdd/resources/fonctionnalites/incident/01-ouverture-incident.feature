# language: fr
@confiance @incident @VS-206 @VS-155
Fonctionnalité: Ouverture d'un incident de sécurité depuis la console
  L'officier de sécurité de garde ouvre l'incident (plan de compromission, § 2) ; tout autre membre du personnel le lui
  signale. La cause vient du référentiel ; si elle concerne une clé, l'incident indique la procédure du plan à suivre.
  L'ouverture est consignée au journal chaîné, sans le constat, qui reste au registre des incidents. Interne à l'ICP :
  rien n'est publié sur la page d'état publique. Route interne en mTLS.
  Cas d'usage : OuvrirIncident, ConsulterIncidents.

  Contexte:
    Étant donné l'officier de sécurité "officier-garde" et l'auditeur "auditeur-interne"

  Scénario: Une clé compromise ouvre l'incident et renvoie à la procédure du plan
    Quand "officier-garde" ouvre un incident de cause "cle-unite-horodatage" sur le site "b" : "Clé TSA du site B exposée."
    Alors l'incident est ouvert et indique la section "3.2" du plan de compromission
    Et le journal consigne "incident-ouvert" par "officier-garde" sans le constat
    Et l'incident figure parmi les incidents ouverts

  Scénario: Une dérive d'horloge ouvre l'incident sans procédure de compromission
    Quand "officier-garde" ouvre un incident de cause "derive-horloge" sur le site "b" : "Écart de +142 ms, site B suspendu."
    Alors l'incident est ouvert sans procédure de compromission

  Scénario: L'auditeur interne n'ouvre pas d'incident
    Quand "auditeur-interne" ouvre un incident de cause "derive-horloge" sur le site "b" : "Dérive."
    Alors l'ouverture est refusée avec le statut 403 et le code "habilitation-insuffisante"

  Scénario: Un constat qui cite un courriel est refusé sans être recopié
    Quand "officier-garde" ouvre un incident de cause "autre" sur le site "a" : "Prévenir a.tremblay@vina.ca"
    Alors l'ouverture est refusée avec le statut 400 et le code "parametres-invalides"
    Et le refus ne recopie pas "a.tremblay"
