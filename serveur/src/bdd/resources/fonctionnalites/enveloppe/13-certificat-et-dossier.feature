# language: fr
@serveur @enveloppe
Fonctionnalité: Certificat de réalisation et dossier de preuve
  Une fois l'enveloppe terminée, l'expéditeur obtient un certificat de réalisation (PDF/A-2b scellé) et l'auditeur un
  dossier de preuve dont le manifeste signé se vérifie hors de VinaSign ; chaque accès est consigné.
  Cas d'usage : ProduireCertificat, ExporterPreuve.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "RH" a envoyé une enveloppe signée par "Alice" puis "Bruno", puis finalisée

  @VS-072
  Scénario: Le certificat de réalisation est un PDF/A scellé qui nomme les signataires et le document final
    Quand "RH" demande le certificat de réalisation de l'enveloppe
    Alors le certificat est un PDF/A-2b conforme, scellé et vérifiable publiquement
    Et le certificat nomme "Alice" et "Bruno" et l'empreinte du document final
    Et le journal de l'enveloppe relate "certificat-produit"

  @VS-073
  Scénario: Le dossier de preuve se vérifie hors de VinaSign
    Quand la plateforme ancre le journal des enveloppes
    Et "RH" exporte le dossier de preuve de l'enveloppe
    Alors la réponse a le statut 200
    Et le dossier contient les documents original et final, le certificat, le journal et un manifeste signé
    Et le manifeste du dossier donne l'empreinte de chaque fichier et sa signature se vérifie hors de VinaSign
    Et le journal exporté dans le dossier se revérifie hors de la plateforme
    Et le contenu du dossier est lisible comme texte d'aide à la vérification
    Et le journal de l'enveloppe relate "preuve-exportee"

  @VS-072 @VS-073
  Scénario: Une autre organisation n'obtient ni certificat ni dossier
    Étant donné "Intrus", une application de "Clinique B" qui gère des enveloppes
    Quand "Intrus" demande le certificat de réalisation de l'enveloppe
    Alors la réponse a le statut 404
    Quand "Intrus" exporte le dossier de preuve de l'enveloppe
    Alors la réponse a le statut 404
    Et aucun dossier de preuve n'est rendu

  @VS-072 @VS-073
  Scénario: Sans la portée de lecture des preuves, ni certificat ni dossier
    Étant donné "Lecture", une application de "Clinique A" qui n'a que la portée d'enveloppe "enveloppes-lire"
    Quand "Lecture" demande le certificat de réalisation de l'enveloppe
    Alors la réponse a le statut 403
    Quand "Lecture" exporte le dossier de preuve de l'enveloppe
    Alors la réponse a le statut 403
