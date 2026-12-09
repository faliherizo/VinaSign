# language: fr
@VS-180 @statut
Fonctionnalité: Répondeur OCSP de production
  En tant que vérificateur,
  je veux interroger le statut des certificats Vina auprès du répondeur de Vina
  afin de valider une signature sans dépendre d'une autorité tierce.

  Contexte:
    Étant donné un certificat de TSA émis par l'AC "signatures"

  Scénario: Un certificat émis et non révoqué est bon, réponse vérifiée par openssl
    Quand openssl interroge le répondeur sur ce certificat
    Alors openssl vérifie la réponse et lit le statut "good"
    Et le nonce d'openssl est repris dans la réponse

  Scénario: Un certificat révoqué est rendu révoqué avec son motif
    Étant donné ce certificat est révoqué au registre pour le motif "compromission-cle"
    Quand openssl interroge le répondeur sur ce certificat
    Alors openssl vérifie la réponse et lit le statut "revoked"
    Et le motif lu est "keyCompromise"

  Scénario: Un numéro jamais émis n'est jamais bon
    Quand openssl interroge le répondeur sur le numéro "0x7a11ce0000000001" de l'AC "signatures"
    Alors openssl vérifie la réponse et lit le statut "unknown"

  Scénario: Une AC qui n'est pas servie par ce répondeur est refusée
    Quand openssl interroge le répondeur sur ce certificat en désignant une autre AC émettrice
    Alors le répondeur refuse : "unauthorized"

  Scénario: Une demande illisible reçoit une réponse malformedRequest
    Quand un client envoie au répondeur une demande illisible
    Alors la réponse OCSP a le statut "malformedRequest"

  Scénario: La forme GET de la RFC 6960 rend le même statut
    Quand un client interroge le répondeur par GET sur ce certificat
    Alors la réponse OCSP signée donne le statut "good"
