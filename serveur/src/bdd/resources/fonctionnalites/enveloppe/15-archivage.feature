# language: fr
@serveur @enveloppe @VS-132
Fonctionnalité: Archivage à long terme du document final
  La plateforme évalue chaque document final pour sa conservation à long terme : il devient le premier état archivé, et
  un renouvellement d'horodatage impossible à l'échéance est signalé sans rien conserver de faux.
  Cas d'usage : RenouvelerArchives.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a envoyé une enveloppe signée par "Alice" puis "Bruno", puis finalisée

  Scénario: Le document final devient le premier état archivé, une seule fois
    Quand la plateforme évalue les archives jusqu'à atteindre celle de l'enveloppe
    Alors le document final devient le premier état archivé, sans échéance de renouvellement
    Et une nouvelle évaluation des archives ne l'archive pas une seconde fois

  Scénario: Un renouvellement impossible à l'échéance est signalé et ne conserve rien
    Étant donné la plateforme évalue les archives jusqu'à atteindre celle de l'enveloppe
    Et l'archive de l'enveloppe arrive à échéance de renouvellement
    Quand la plateforme renouvelle les archives sans autorité d'horodatage configurée
    Alors l'échec du renouvellement est signalé et aucun nouvel état n'est conservé
