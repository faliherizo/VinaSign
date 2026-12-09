# language: fr
@serveur @enveloppe @VS-070
Fonctionnalité: Finalisation du document signé
  Après la dernière signature, la plateforme compose le document final (valeurs saisies, signatures), le scelle de son
  cachet une seule fois, complète l'enveloppe et en avise l'application et les signataires ; une reprise ne rescelle pas.
  Cas d'usage : FinaliserEnveloppes.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a envoyé une enveloppe à signer par "Alice" puis "Bruno", avec leurs champs

  Scénario: Une enveloppe qui attend encore une signature n'est pas finalisée
    Étant donné "Alice" a signé l'enveloppe en dessinant
    Quand la plateforme finalise les enveloppes
    Alors l'enveloppe est au statut "envoyee"
    Et aucun document final n'existe pour l'enveloppe

  Scénario: Après la dernière signature, le document final est composé, scellé une fois et vérifiable
    Étant donné "Alice" a signé l'enveloppe en dessinant
    Et "Bruno" a signé l'enveloppe en tapant son nom
    Quand la plateforme finalise les enveloppes
    Alors l'enveloppe est au statut "terminee"
    Et le document final porte un seul sceau, les valeurs saisies et le nom tapé par "Bruno"
    Et la vérification publique dit le document final intègre
    Et la boîte d'envoi des webhooks de l'enveloppe contient exactement "envelope.sent, signer.signed, signer.signed, envelope.completed"
    Et chaque signataire de l'enveloppe reçoit par courriel la confirmation de la signature terminée

  Scénario: Une reprise après interruption réutilise le document final sans le resceller
    Étant donné "Alice" a signé l'enveloppe en dessinant
    Et "Bruno" a signé l'enveloppe en tapant son nom
    Et la plateforme finalise les enveloppes
    Et la finalisation de l'enveloppe a été interrompue après la composition du document final
    Quand la plateforme finalise les enveloppes
    Alors l'enveloppe est au statut "terminee"
    Et le document final est celui de la première finalisation, sans second scellement
