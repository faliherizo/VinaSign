# language: fr
@serveur @session
Fonctionnalité: Ouverture de la session du signataire et consentement
  Le lien personnel reçu par le signataire ouvre une session courte ; il consent à la version en vigueur du texte avant
  de pouvoir signer.
  Cas d'usage : EmettreLiens, OuvrirSession, Consentir, ConsentementPrealable.

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"
    Et une enveloppe envoyée par l'application d'envoi à "Alice" puis "Bruno", dans cet ordre

  @VS-040
  Scénario: À l'envoi, seul le premier signataire reçoit un lien, qui ouvre sa session
    Alors seul "Alice" a reçu un lien de signature
    Et seule l'empreinte du lien de "Alice" est conservée
    Quand "Alice" ouvre son lien de signature
    Alors la réponse a le statut 200
    Et la session de "Alice" lui permet d'agir sans consentement encore donné

  @VS-041
  Scénario: Le consentement à la version en vigueur est retenu avec l'empreinte du texte affiché
    Étant donné "Alice" a ouvert sa session de signataire
    Quand "Alice" consent à la version de consentement affichée
    Alors la réponse a le statut 200
    Et l'empreinte consignée est celle du texte de consentement affiché à "Alice"
    Et la session rouverte de "Alice" retient son consentement

  @VS-041
  Scénario: Un consentement à une autre version que celle en vigueur est refusé
    Étant donné "Alice" a ouvert sa session de signataire
    Quand "Alice" consent à la version de consentement "version-ancienne"
    Alors la réponse a le statut 409

  @VS-041
  Scénario: Aucune signature sans consentement préalable
    Étant donné "Alice" a ouvert sa session de signataire
    Quand "Alice" signe depuis sa session
    Alors la réponse a le statut 403
    Et le type de problème rendu est "consentement-requis"

  @VS-040
  Scénario: Un lien inconnu est introuvable et un jeton démesuré est refusé à la validation
    Quand on ouvre un lien de signature inconnu
    Alors la réponse a le statut 404
    Quand on ouvre un lien de signature démesuré
    Alors la réponse a le statut 400

  @VS-040
  Scénario: Sans session valide, le signataire n'est pas authentifié
    Quand on consent sans session de signataire
    Alors la réponse a le statut 401
    Quand on consent avec une session de signataire inconnue
    Alors la réponse a le statut 401

  @VS-040
  Scénario: Une session expirée n'authentifie plus
    Étant donné "Alice" a ouvert sa session de signataire
    Et la session de "Alice" a expiré
    Quand "Alice" consent à la version de consentement affichée
    Alors la réponse a le statut 401
