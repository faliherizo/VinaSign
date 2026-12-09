# language: fr
@serveur @session
Fonctionnalité: Vérification d'identité du signataire
  Quand le niveau exigé demande une identité vérifiée, le signataire est envoyé chez le fournisseur ; seul le rappel
  signé du fournisseur élève la session ; la signature ne passe qu'ensuite et la preuve consigne la vérification.
  Cas d'usage : VerifierIdentite, NiveauPrealable.

  Contexte:
    Étant donné l'application d'envoi de "Clinique A"
    Et une enveloppe envoyée par l'application d'envoi à "Héloïse" au niveau exigeant une vérification d'identité
    Et "Héloïse" a ouvert sa session de signataire et consenti

  @VS-131
  Scénario: Le rappel signé du fournisseur élève la session, la signature passe et la preuve le consigne
    Quand "Héloïse" signe depuis sa session
    Alors la réponse a le statut 403
    Quand "Héloïse" démarre la vérification de son identité
    Alors "Héloïse" est envoyée chez le fournisseur dans sa langue
    Et la vérification suivie par "Héloïse" est "en-cours"
    Quand le fournisseur rappelle que la vérification a réussi
    Alors la réponse a le statut 204
    Quand le fournisseur rappelle que la vérification a réussi
    Alors la réponse a le statut 204
    Et la vérification suivie par "Héloïse" est "reussie"
    Quand le fournisseur rappelle que la vérification a échoué
    Alors la réponse a le statut 403
    Quand "Héloïse" signe depuis sa session
    Alors la réponse a le statut 204
    Et la preuve de "Héloïse" consigne le fournisseur, la méthode et l'assurance de la vérification

  @VS-131
  Scénario: Un rappel qui ne vient pas du fournisseur, ou d'une référence inconnue, est refusé
    Étant donné "Héloïse" démarre la vérification de son identité
    Quand un rappel de réussite arrive signé d'un autre secret
    Alors la réponse a le statut 403
    Quand un rappel de réussite arrive pour une référence inconnue
    Alors la réponse a le statut 403
    Et la vérification suivie par "Héloïse" est "en-cours"

  @VS-131
  Scénario: Une vérification échouée ne donne rien et reste propre à sa session
    Étant donné "Héloïse" démarre la vérification de son identité
    Quand le fournisseur rappelle que la vérification a échoué
    Alors la réponse a le statut 204
    Quand "Héloïse" signe depuis sa session
    Alors la réponse a le statut 403
    Étant donné une enveloppe envoyée par l'application d'envoi à "Iris" au niveau exigeant une vérification d'identité
    Et "Iris" a ouvert sa session de signataire
    Quand "Iris" consulte la vérification d'une autre session
    Alors la réponse a le statut 404
    Quand on démarre une vérification d'identité sans session de signataire
    Alors la réponse a le statut 401
