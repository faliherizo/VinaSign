# language: fr
@serveur @session
Fonctionnalité: Liens consommés, émis au tour suivant ou révoqués
  Après une signature, le lien du signataire est consommé et le signataire suivant reçoit le sien ; un refus termine
  l'enveloppe et révoque les liens des autres ; une annulation révoque tous les liens.
  Cas d'usage : ConsommerLiens, EmettreLiens, RevoquerLiens.

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"

  @VS-040
  Scénario: Après la signature, le lien rejoué est consommé et le signataire suivant est invité
    Étant donné une enveloppe envoyée par l'application d'envoi à "Alice" puis "Bruno", dans cet ordre
    Et "Bruno" n'a reçu aucun lien de signature
    Et "Alice" a ouvert sa session de signataire et consenti
    Quand "Alice" signe depuis sa session
    Alors la réponse a le statut 204
    Et le lien de signature de "Alice" rend le statut 410
    Et le type de problème rendu est "lien-consomme"
    Et "Bruno" a reçu un lien de signature
    Et le lien de signature de "Bruno" rend le statut 200

  @VS-040
  Scénario: Un refus termine l'enveloppe : le lien de l'autre signataire est révoqué
    Étant donné une enveloppe envoyée par l'application d'envoi à "Alice" et "Bruno", en parallèle
    Et "Alice" a ouvert sa session de signataire
    Quand "Alice" refuse de signer depuis sa session
    Alors la réponse a le statut 204
    Et le lien de signature de "Alice" rend le statut 410
    Et le lien de signature de "Bruno" rend le statut 404

  @VS-025
  Scénario: L'annulation de l'enveloppe révoque ses liens
    Étant donné une enveloppe envoyée par l'application d'envoi à "Alice"
    Quand l'application d'envoi annule l'enveloppe
    Alors la réponse a le statut 200
    Et le lien de signature de "Alice" rend le statut 404
