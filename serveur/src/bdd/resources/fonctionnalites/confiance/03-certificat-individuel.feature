# language: fr
@serveur @confiance @VS-173
Fonctionnalité: Signature par un certificat individuel éphémère
  Pour un signataire dont l'identité est vérifiée, la plateforme génère une clé dans son module, obtient de l'AC Vina un
  certificat à son nom en transmettant l'attestation de la vérification, signe une seule fois, puis détruit la clé
  (VS-ADR-012). Cas d'usage : SignerAvecCertificatIndividuel.

  Scénario: La signature se vérifie avec le certificat émis, et la clé ne sert qu'une fois
    Étant donné un signataire dont l'identité a été vérifiée au niveau "substantiel"
    Quand la plateforme signe pour lui avec un certificat individuel
    Alors la signature se vérifie avec le certificat émis à son nom
    Et l'autorité a reçu l'attestation de la vérification avec une preuve de possession de la clé
    Et la clé a été détruite dans le module

  Scénario: Un refus de l'autorité empêche toute signature et détruit la clé
    Étant donné un signataire dont l'identité a été vérifiée au niveau "substantiel"
    Et l'autorité refuse l'émission individuelle
    Quand la plateforme signe pour lui avec un certificat individuel
    Alors aucune signature n'est produite
    Et la clé a été détruite dans le module
