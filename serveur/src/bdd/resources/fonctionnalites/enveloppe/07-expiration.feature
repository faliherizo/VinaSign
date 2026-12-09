# language: fr
@serveur @enveloppe @VS-025
Fonctionnalité: Expiration des enveloppes échues
  À l'échéance, la plateforme expire une enveloppe envoyée encore en attente de signatures, une seule fois, et publie
  l'événement ; une enveloppe expirée ne se pilote plus.
  Cas d'usage : ExpirerEnveloppes.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes

  Scénario: Une enveloppe échue expire une seule fois et publie l'événement
    Étant donné "RH" a envoyé une enveloppe en mode "empreinte" échéant dans 2 secondes, pour le signataire "Alice"
    Quand l'échéance de l'enveloppe passe et la plateforme expire les enveloppes échues deux fois
    Alors l'enveloppe est au statut "expiree"
    Et la boîte d'envoi des webhooks de l'enveloppe contient exactement "envelope.sent, envelope.expired"
    Quand "RH" annule l'enveloppe
    Alors l'API des enveloppes refuse avec le motif "transition-enveloppe-interdite"

  Scénario: Une enveloppe dont l'échéance n'est pas passée n'expire pas
    Étant donné "RH" a envoyé une enveloppe en mode "empreinte" pour le signataire "Alice"
    Quand la plateforme expire les enveloppes échues
    Alors l'enveloppe est au statut "envoyee"
