# language: fr
@serveur @enveloppe @VS-130
Fonctionnalité: Signature avancée avec un certificat personnel
  Quand le niveau exigé d'un signataire demande un certificat personnel, sa signature PAdES est apposée au moment où il
  signe : un certificat éphémère est émis à son nom sur sa vérification d'identité récente, signe une révision
  incrémentale du document, puis la clé est détruite. Le signataire suivant signe cette révision ; la finalisation scelle
  la dernière par-dessus, sans invalider la signature personnelle (VS-ADR-013).
  Cas d'usage : AgirCommeSignataire, ReviserDocument, FinaliserEnveloppes.

  Contexte:
    Étant donné "Clara", une application de "Clinique A" qui gère des enveloppes
    Et "Clara" a envoyé une enveloppe à signer par "Paul" avec un certificat personnel, puis par "Marie"
    Et "Paul" a ouvert son invitation et consenti

  Scénario: La signature personnelle est apposée quand le signataire agit, et le sceau s'ajoute par-dessus
    Quand "Paul" signe en tapant son nom et en remplissant ses champs
    Alors la réponse a le statut 403
    Quand "Paul" fait vérifier son identité
    Et "Paul" signe en tapant son nom et en remplissant ses champs
    Alors la réponse a le statut 204
    Et le journal de l'enveloppe consigne la signature personnelle de "Paul"
    Quand "Marie" ouvre son invitation, consent et lit le document à signer
    Alors le document lu porte la signature personnelle valide de "Paul"
    Quand "Marie" signe en tapant son nom et en remplissant ses champs
    Alors la réponse a le statut 204
    Quand la plateforme finalise les enveloppes
    Alors le document final porte la signature personnelle de "Paul" puis le sceau, toutes deux valides
    Et le document final porte les noms tapés par "Paul" et par "Marie"

  Scénario: Une vérification d'identité trop ancienne ne permet pas de signer
    Étant donné "Paul" a fait vérifier son identité il y a 20 minutes
    Quand "Paul" signe en tapant son nom et en remplissant ses champs
    Alors la réponse a le statut 403
    Et le refus nomme le problème "verification-identite-perimee"
    Et aucune révision du document n'existe

  Scénario: Un refus de l'autorité laisse le signataire réessayer, sans rien consigner
    Étant donné "Paul" fait vérifier son identité
    Et l'autorité refuse l'émission individuelle
    Quand "Paul" signe en tapant son nom et en remplissant ses champs
    Alors la réponse a le statut 409
    Et le refus nomme le problème "signature-personnelle-indisponible"
    Et aucune révision du document n'existe
    Et "Paul" n'a pas encore signé
