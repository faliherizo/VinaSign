# language: fr
@serveur @enveloppe @VS-071
Fonctionnalité: Journal de preuve inaltérable
  Chaque événement d'une enveloppe est chaîné par empreinte, en ajout seul ; la plateforme ancre périodiquement le
  journal sous la signature de son cachet. La vérification décèle une altération naïve comme une chaîne recalculée.
  Cas d'usage : VerifierJournal, AncrerJournal.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a créé une enveloppe en mode "empreinte" et en a redéfini les signataires

  Scénario: Le journal est intègre, puis couvert par un ancrage signé
    Alors le journal de l'enveloppe est intègre et pas encore ancré
    Quand la plateforme ancre le journal des enveloppes
    Alors le journal de l'enveloppe est intègre et couvert par un ancrage intact
    Et un nouvel ancrage n'a rien à ancrer

  Scénario: Le journal est en ajout seul, même pour le propriétaire de la base
    Étant donné la plateforme ancre le journal des enveloppes
    Alors même le propriétaire de la base ne peut ni modifier ni supprimer un événement du journal, ni un ancrage

  Scénario: Une falsification naïve rompt la chaîne au maillon modifié
    Étant donné la plateforme ancre le journal des enveloppes
    Quand l'acteur du deuxième événement du journal est falsifié directement en base
    Alors la vérification du journal le dit altéré, rompu au maillon 2

  Scénario: Une chaîne recalculée paraît cohérente, mais l'ancrage la trahit
    Étant donné la plateforme ancre le journal des enveloppes
    Quand l'acteur du deuxième événement du journal est falsifié directement en base
    Et la chaîne d'empreintes du journal est recalculée après la falsification
    Alors la chaîne paraît cohérente mais l'ancrage signé trahit l'altération

  Scénario: Une autre organisation ne lit pas le journal de l'enveloppe
    Étant donné "Intrus", une application de "Clinique B" qui gère des enveloppes
    Quand "Intrus" vérifie l'intégrité du journal de l'enveloppe
    Alors la réponse a le statut 404
