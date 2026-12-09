# language: fr
@confiance @VS-173
Fonctionnalité: Certificat individuel éphémère émis sur identité vérifiée
  La plateforme transmet le sujet de son signataire, sa demande PKCS#10 et l'attestation de la vérification d'identité.
  Sans opérateur, l'AC Signatures émet un certificat d'une heure au plus si le niveau d'assurance est accepté et si la
  vérification est récente. Le journal de confiance trace l'attestation, jamais le sujet (VS-ADR-012).

  Scénario: Une identité vérifiée à l'instant obtient un certificat éphémère
    Quand la plateforme demande un certificat individuel pour une identité vérifiée il y a 1 minute au niveau "substantiel"
    Alors un certificat individuel signé par l'AC Signatures est délivré pour la clé de la demande, valide une heure au plus
    Et le journal trace l'émission individuelle avec la référence de la vérification, sans le sujet

  Scénario: Une vérification d'identité trop ancienne est refusée
    Quand la plateforme demande un certificat individuel pour une identité vérifiée il y a 20 minutes au niveau "substantiel"
    Alors l'émission individuelle est refusée avec le statut 422

  Scénario: Un niveau d'assurance non accepté est refusé
    Quand la plateforme demande un certificat individuel pour une identité vérifiée il y a 1 minute au niveau "faible"
    Alors l'émission individuelle est refusée avec le statut 422
