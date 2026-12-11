# language: fr
@confiance @VS-155
Fonctionnalité: Consultation du journal par la console
  La console parcourt le journal des plus récentes entrées aux plus anciennes, filtré par type d'opération et par jours
  UTC, page par page avec un curseur de rang. La vérification dit quand la tête a été ancrée pour la dernière fois.
  Cas d'usage : ConsulterJournal.

  Scénario: La console parcourt les entrées d'un type par pages
    Étant donné le service a consigné 3 opérations "certificat-emis"
    Quand la console lit les entrées "certificat-emis" du jour, 2 par page
    Alors la page donne les 2 dernières entrées consignées, la plus récente en tête
    Et la page suivante commence par la première entrée consignée

  Scénario: Un filtre invalide est refusé avec un code stable
    Quand la console lit les entrées avec le filtre "limite=500"
    Alors la console reçoit le statut 400 et le code "parametres-invalides"

  Scénario: La vérification annonce le dernier ancrage par un jeton VinaSign Time
    Étant donné le service a consigné l'opération "certificat-emis" sur "certificat:0e" par "systeme"
    Et la tête du journal est ancrée par VinaSign Time
    Quand la console vérifie le journal
    Alors le journal est intègre et son dernier ancrage est l'instant du dernier jeton conservé
