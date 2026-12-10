# language: fr
@serveur @enveloppe @VS-112
Fonctionnalité: Conservation des renseignements personnels
  À l'échéance de sa durée de conservation (référentiel « duree-conservation », valeur commune ou propre à
  l'organisation), une enveloppe terminée, annulée, expirée ou refusée est pseudonymisée : noms, courriels, références
  et valeurs saisies quittent la base, ses objets quittent le stockage, et son journal de preuve reste entier et
  vérifiable. Les boîtes d'envoi ne gardent pas les destinataires au-delà de leur propre durée.
  Cas d'usage : PseudonymiserEnveloppes, PurgerBoitesEnvoi.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a créé une enveloppe en mode "document" et en a redéfini les signataires
    Et "RH" a déposé et confirmé un PDF de 2 pages dans l'enveloppe
    Et "RH" annule l'enveloppe

  Scénario: Avant l'échéance, rien n'est effacé
    Quand la tâche de conservation passe 1 an plus tard
    Alors les signataires de l'enveloppe gardent leur nom et leur courriel

  Scénario: À l'échéance, l'enveloppe est pseudonymisée et son journal reste intègre
    Quand la tâche de conservation passe 11 ans plus tard
    Alors les signataires de l'enveloppe ne sont plus désignés que par leur rang, sans courriel ni téléphone, et sa référence externe est effacée
    Et l'événement "enveloppe-pseudonymisee" clôt le journal de l'enveloppe
    Et le journal de l'enveloppe est intègre et pas encore ancré
    Et les documents de l'enveloppe ont quitté le stockage
    Quand la tâche de conservation passe 12 ans plus tard
    Alors l'enveloppe n'a été pseudonymisée qu'une fois

  Scénario: Un objet encore sous verrou d'immuabilité est repris plus tard, sans bloquer la pseudonymisation
    Quand la tâche de conservation passe 11 ans plus tard alors que le stockage tient encore ses objets sous verrou
    Alors les signataires de l'enveloppe ne sont plus désignés que par leur rang, sans courriel ni téléphone, et sa référence externe est effacée
    Et chaque objet de l'enveloppe attend son prochain essai, un jour plus tard, et reste dans le stockage

  Scénario: Une durée propre à l'organisation prolonge la conservation
    Étant donné "Clinique A" conserve ses enveloppes pendant "P20Y"
    Quand la tâche de conservation passe 11 ans plus tard
    Alors les signataires de l'enveloppe gardent leur nom et leur courriel

  Scénario: Les boîtes d'envoi ne gardent pas les destinataires au-delà de leur durée
    Étant donné pour "Clinique A" un courriel envoyé il y a 31 jours et un autre envoyé hier
    Quand la purge des boîtes d'envoi passe
    Alors seul le courriel envoyé hier reste dans la boîte d'envoi
