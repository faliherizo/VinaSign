"""Description des écrans de la piste Confiance, rendus par generer.py.

Les valeurs (motifs, fournisseurs, juridictions, opérations, organisations) sont des exemples : à l'écran, chaque
liste vient d'un référentiel de l'API dans la langue courante.
"""

P = ("pastille",)

ECRANS = {
    # ------------------------------------------------------------------------------------------ console d'exploitation
    "01-supervision": {
        "titre": "Supervision de la confiance", "gabarit": "console", "actif": "Supervision",
        "etats": [
            {"cle": "nominal", "nom": "tout est nominal",
             "description": "Console d'exploitation : état de VinaSign Time sur deux sites, des autorités de "
                            "certification, du répondeur OCSP, des CRL et des HSM ; sources de temps détaillées.",
             "blocs": [
                 ("titre", 1, "Supervision de la confiance", "Mis à jour il y a 12 s. Les mesures se rafraîchissent "
                                                             "toutes les 30 s ; un changement d'état est annoncé."),
                 ("grille", [
                     [("carte", "VinaSign Time — site A", [
                         ("État", ("pastille", "succes", "Émet des jetons")),
                         ("Écart d'horloge", "+0,38 ms (tolérance ± 100 ms)"),
                         ("Sources de temps", "3 sur 3 synchronisées (NTS)"),
                         ("p95 sur 1 h", "41 ms (objectif < 300 ms)")], None, "succes")],
                     [("carte", "VinaSign Time — site B", [
                         ("État", ("pastille", "succes", "Émet des jetons")),
                         ("Écart d'horloge", "−0,52 ms (tolérance ± 100 ms)"),
                         ("Sources de temps", "3 sur 3 synchronisées (NTS)"),
                         ("p95 sur 1 h", "47 ms (objectif < 300 ms)")], None, "succes")],
                     [("carte", "Statut des certificats", [
                         ("Répondeur OCSP", ("pastille", "succes", "Répond (sonde 9 s)")),
                         ("CRL « Signatures »", "n° 1 284, prochaine dans 5 h 10"),
                         ("CRL « Infrastructure »", "n° 312, prochaine dans 5 h 10"),
                         ("CRL racine", "n° 4, échéance 2027-06-01")], None, "succes")],
                 ]),
                 ("grille", [
                     [("tableau", ["Autorité", "Clé (HSM)", "Certificat valide jusqu'au", "État"], [
                         ["Racine VinaSign", "Hors ligne (coffre)", "2046-12-18", ("pastille", "neutre", "Hors ligne")],
                         ["AC Signatures", "HSM site A, partition 2", "2036-12-18", ("pastille", "succes", "En service")],
                         ["AC Infrastructure", "HSM site A, partition 3", "2036-12-18", ("pastille", "succes", "En service")],
                         ["TSA site B", "HSM site B, partition 4", "2032-12-18 (usage jusqu'au 2027-12-18)",
                          ("pastille", "succes", "En service")],
                     ], "Autorités et clés")],
                     [("tableau", ["Source de temps", "Protocole", "Écart", "État"], [
                         ["UTC(NRC) — CNRC", "NTS", "+0,21 ms", ("pastille", "succes", "Retenue")],
                         ["Source UTC 2", "NTS", "+0,44 ms", ("pastille", "succes", "Retenue")],
                         ["Source UTC 3", "NTS", "+0,63 ms", ("pastille", "succes", "Retenue")],
                     ], "Sources de temps du site A")],
                 ], [3, 2]),
             ]},
            {"cle": "derive", "nom": "dérive d'horloge sur le site B",
             "description": "Le site B a dépassé la tolérance : il refuse d'émettre, le site A reprend la charge, "
                            "une alerte est levée et les mesures sont conservées.",
             "blocs": [
                 ("titre", 1, "Supervision de la confiance", "Mis à jour il y a 4 s."),
                 ("bandeau", "erreur", "VinaSign Time, site B : émission suspendue",
                  "Écart d'horloge de +142 ms, au-delà de la tolérance de ± 100 ms depuis 10 h 42 min 07 s. Le site B "
                  "refuse toute demande ; le site A sert seul les jetons. Aucun jeton n'a été émis hors tolérance."),
                 ("grille", [
                     [("carte", "VinaSign Time — site A", [
                         ("État", ("pastille", "succes", "Émet des jetons")),
                         ("Écart d'horloge", "+0,41 ms (tolérance ± 100 ms)"),
                         ("Charge", "100 % des demandes")], None, "succes")],
                     [("carte", "VinaSign Time — site B", [
                         ("État", ("pastille", "erreur", "Refuse d'émettre")),
                         ("Écart d'horloge", "+142 ms (tolérance ± 100 ms)"),
                         ("Sources de temps", "1 sur 3 joignable"),
                         ("Depuis", "10 h 42 min 07 s")],
                       [("Voir les mesures", "secondaire"), ("Ouvrir l'incident", "principal")], "erreur")],
                 ]),
                 ("tableau", ["Source de temps", "Protocole", "Écart", "État"], [
                     ["UTC(NRC) — CNRC", "NTS", "—", ("pastille", "erreur", "Injoignable")],
                     ["Source UTC 2", "NTS", "—", ("pastille", "erreur", "Injoignable")],
                     ["Source UTC 3", "NTS", "+142 ms", ("pastille", "alerte", "Seule source")],
                 ], "Sources de temps du site B"),
             ]},
        ],
    },
    "02-demandes": {
        "titre": "Demandes de certificats", "gabarit": "console", "actif": "Demandes",
        "etats": [
            {"cle": "a-approuver", "nom": "demande à approuver",
             "description": "Autorité d'enregistrement : liste des demandes de cachet et détail d'une demande, avec "
                            "approbation ou refus motivé par un opérateur distinct du demandeur.",
             "blocs": [
                 ("titre", 1, "Demandes de certificats", "3 demandes attendent une décision."),
                 ("grille", [
                     [("tableau", ["Organisation", "Certificat", "Reçue le", "État"], [
                         [("lien", "Clinique Rivière-Claire"), "Cachet d'organisation", "2027-03-02",
                          ("pastille", "info", "À approuver")],
                         [("lien", "Ville de Lévis"), "Cachet d'organisation", "2027-03-01", ("pastille", "info", "À approuver")],
                         [("lien", "Centre Horizon"), "Renouvellement de cachet", "2027-02-28", ("pastille", "info", "À approuver")],
                     ])],
                     [("carte", "Clinique Rivière-Claire — cachet d'organisation", [
                         ("Organisation vérifiée", ("pastille", "succes", "Oui, le 2027-03-01 (VS-122)")),
                         ("Nom distinctif demandé", ("code", "CN=Clinique Rivière-Claire, O=Clinique Rivière-Claire, C=CA")),
                         ("Profil", "Cachet d'organisation v2 (EN 319 412-3)"),
                         ("Clé", "Générée dans le HSM, non exportable"),
                         ("Demandée par", "Opérateur A. Tremblay"),
                     ]),
                      ("champ", "Motif de refus (obligatoire pour refuser)", "…Choisir un motif", None, "liste"),
                      ("boutons", [("Approuver et émettre", "principal"), ("Refuser", "secondaire")])],
                 ], [2, 3]),
             ]},
            {"cle": "meme-personne", "nom": "le demandeur ne peut pas approuver",
             "description": "La personne connectée a saisi la demande : l'approbation lui est refusée et le motif "
                            "est expliqué ; un autre opérateur doit décider.",
             "blocs": [
                 ("titre", 1, "Demandes de certificats", None),
                 ("carte", "Centre Horizon — renouvellement de cachet", [
                     ("Demandée par", "Vous (S. Gagnon), le 2027-02-28"),
                     ("Profil", "Cachet d'organisation v2 (EN 319 412-3)")]),
                 ("bandeau", "alerte", "Vous avez saisi cette demande : un autre opérateur doit la décider",
                  "Le double contrôle exige que la personne qui approuve diffère de celle qui demande. La demande reste "
                  "dans la file des autres opérateurs."),
                 ("boutons", [("Approuver et émettre", "desactive"), ("Retour aux demandes", "secondaire")]),
             ]},
        ],
    },
    "03-revocation": {
        "titre": "Révoquer un certificat", "gabarit": "console", "actif": "Révocations",
        "etats": [
            {"cle": "saisie", "nom": "saisie de la révocation",
             "description": "Formulaire de révocation : certificat retrouvé par numéro de série, motif RFC 5280 tiré "
                            "du référentiel, effet annoncé ; la révocation exige un second contrôle.",
             "blocs": [
                 ("titre", 1, "Révoquer un certificat", "La révocation est définitive. Elle exige l'accord d'une "
                                                        "seconde personne avant de prendre effet."),
                 ("etapes", ["Demande de révocation", "Second contrôle", "Publiée (OCSP et CRL)"], 0),
                 ("grille", [
                     [("champ", "Numéro de série", "4F:2A:91:0C:7D:13:E8:55", "Hexadécimal, tel qu'il figure au certificat.", "code"),
                      ("carte", "Certificat trouvé", [
                          ("Titulaire", "Clinique Rivière-Claire (cachet)"),
                          ("Émis par", "AC Signatures"),
                          ("Valide", "2027-03-02 → 2030-03-02"),
                          ("État actuel", ("pastille", "succes", "Valide"))])],
                     [("radios", "Motif de révocation", [
                         ("Compromission de la clé", "La clé privée est, ou pourrait être, connue d'un tiers.", True),
                         ("Changement d'affiliation", "Le titulaire a changé de nom ou d'organisation.", False),
                         ("Remplacé", "Un nouveau certificat remplace celui-ci.", False),
                         ("Cessation d'activité", "L'organisation n'utilise plus ce certificat.", False)]),
                      ("champ", "Date de compromission présumée", "2027-03-10 09:15 (HNE)", None, "texte"),
                      ("boutons", [("Demander la révocation", "danger"), ("Annuler", "secondaire")])],
                 ]),
             ]},
            {"cle": "second-controle", "nom": "en attente du second contrôle",
             "description": "Vue de la seconde personne : récapitulatif de la demande, confirmation ou rejet ; "
                            "rien n'est publié avant sa décision.",
             "blocs": [
                 ("titre", 1, "Révocation à confirmer", None),
                 ("etapes", ["Demande de révocation", "Second contrôle", "Publiée (OCSP et CRL)"], 1),
                 ("bandeau", "info", "Demandée par A. Tremblay le 2027-03-10 à 09 h 31",
                  "Relisez le motif et le certificat. En confirmant, la révocation est publiée par le répondeur OCSP "
                  "immédiatement et dans la prochaine CRL, au plus tard dans 6 h."),
                 ("carte", "Révocation demandée", [
                     ("Certificat", ("code", "4F:2A:91:0C:7D:13:E8:55")),
                     ("Titulaire", "Clinique Rivière-Claire (cachet)"),
                     ("Motif", "Compromission de la clé"),
                     ("Date de compromission présumée", "2027-03-10 09:15 (HNE)")]),
                 ("boutons", [("Confirmer la révocation", "danger"), ("Rejeter la demande", "secondaire")]),
             ]},
        ],
    },
    "04-journal": {
        "titre": "Journal des opérations de confiance", "gabarit": "console", "actif": "Journal",
        "etats": [
            {"cle": "liste", "nom": "journal filtré",
             "description": "Journal chaîné et ancré des opérations de confiance, filtrable par type d'opération et "
                            "période, exportable avec ses preuves d'intégrité.",
             "blocs": [
                 ("titre", 1, "Journal des opérations de confiance", None),
                 ("bandeau", "succes", "Chaîne intègre : 18 412 entrées vérifiées",
                  "Dernier ancrage par un jeton VinaSign Time le 2027-03-10 à 10 h 00. Vérification refaite à chaque "
                  "consultation."),
                 ("grille", [
                     [("champ", "Type d'opération", "Toutes", None, "liste")],
                     [("champ", "Du", "2027-03-01", None)],
                     [("champ", "Au", "2027-03-10", None)],
                 ]),
                 ("tableau", ["Horodatage (UTC)", "Opération", "Acteur", "Objet", "Empreinte chaînée"], [
                     ["2027-03-10 14:31:02", "Révocation confirmée", "M. Roy (2e contrôle)", "4F:2A:…:55", ("code", "9c1e…a04b")],
                     ["2027-03-10 14:31:02", "Révocation demandée", "A. Tremblay", "4F:2A:…:55", ("code", "77d0…3e19")],
                     ["2027-03-02 16:05:44", "Certificat émis", "M. Roy", "Cachet Rivière-Claire", ("code", "e5b2…910c")],
                     ["2027-03-01 08:00:00", "CRL publiée", "Système", "AC Signatures n° 1 280", ("code", "41aa…7d22")],
                 ]),
                 ("boutons", [("Exporter (JSON signé)", "principal"), ("Vérifier un export", "secondaire")]),
             ]},
        ],
    },
    # --------------------------------------------------------------------------------------- portail (organisation)
    "05-fournisseur": {
        "titre": "Fournisseur de confiance de l'organisation", "gabarit": "portail", "actif": "Confiance",
        "etats": [
            {"cle": "choix", "nom": "choix du fournisseur",
             "description": "Administrateur de l'organisation : choix du fournisseur de confiance et de la "
                            "juridiction, listes tirées des référentiels ; effet expliqué avant l'enregistrement.",
             "blocs": [
                 ("titre", 1, "Confiance", "Qui signe le cachet de votre organisation et horodate vos documents."),
                 ("grille", [
                     [("radios", "Fournisseur de confiance", [
                         ("VinaSign Trust (par défaut)", "Cachet émis par l'AC Vina, horodatage VinaSign Time. Aucun "
                                                         "tiers sur le chemin de signature.", True),
                         ("Autorité tierce configurée", "Pour une exigence contractuelle de votre organisation. "
                                                        "Disponible sur demande.", False)]),
                      ("champ", "Juridiction", "Québec (Canada)", "Détermine les politiques et la terminologie appliquées.", "liste"),
                      ("boutons", [("Enregistrer", "principal"), ("Annuler", "secondaire")])],
                     [("carte", "Votre cachet actuel", [
                         ("Émis par", "AC Signatures (VinaSign)"),
                         ("Valide jusqu'au", "2030-03-02"),
                         ("Renouvellement", "Automatique, 60 jours avant l'échéance")]),
                      ("bandeau", "info", "Ce que voient vos destinataires",
                       "Adobe Reader reconnaît la racine VinaSign après son inscription à sa liste de confiance. "
                       "D'ici là, vos destinataires vérifient sur VinaSign Verify, ou installent la racine.")],
                 ], [3, 2]),
             ]},
        ],
    },
    "06-horodatage": {
        "titre": "Horodatage de vos documents", "gabarit": "portail", "actif": "Confiance",
        "etats": [
            {"cle": "usage", "nom": "usage du mois",
             "description": "Usage de l'horodatage par les applications de l'organisation : quota, consommation par "
                            "application, exemple d'appel.",
             "blocs": [
                 ("titre", 1, "Horodatage", "Vos applications obtiennent un jeton RFC 3161 de VinaSign Time."),
                 ("grille", [
                     [("carte", "Mars 2027", [
                         ("Jetons émis", "18 240 sur 50 000 inclus"),
                         ("Dépassement", "Aucun"),
                         ("Portée requise", ("code", "horodatage"))])],
                     [("tableau", ["Application", "Jetons ce mois", "Dernier appel"], [
                         ["SAD — notes", "12 904", "il y a 3 min"],
                         ["Télésoin — consentements", "5 336", "il y a 41 min"],
                     ])],
                 ], [2, 3]),
                 ("titre", 2, "Appel", None),
                 ("code", ["POST /api/v1/horodatage", "Authorization: Bearer <jeton de l'application>",
                           "Content-Type: application/timestamp-query", "",
                           "→ 200 application/timestamp-reply (jeton signé par VinaSign Time)"]),
             ]},
        ],
    },
    # ------------------------------------------------------------------------------------------------------- public
    "07-verify": {
        "titre": "VinaSign Verify", "gabarit": "public", "actif": "Vérifier un document",
        "etats": [
            {"cle": "depot", "nom": "dépôt du document",
             "description": "Page publique : dépôt d'un PDF signé pour vérification ; le document n'est pas conservé.",
             "blocs": [
                 ("titre", 1, "Vérifier un document signé", "Déposez un PDF signé avec VinaSign. Il est vérifié "
                                                             "puis oublié : rien n'est conservé."),
                 ("depot", "Glissez votre PDF ici, ou choisissez-le", "PDF, 25 Mo au plus"),
                 ("texte", "La vérification suit la norme ETSI EN 319 102-1 et ne fait confiance qu'aux ancres "
                           "publiées sur la page « Ancres de confiance ».", True),
             ]},
            {"cle": "valide", "nom": "signature valide",
             "description": "Résultat en langage clair (qui, quand, document intact), puis rapport technique repliable.",
             "blocs": [
                 ("titre", 1, "Résultat de la vérification", "contrat-de-service.pdf"),
                 ("bandeau", "succes", "Les 2 signatures sont valides et le document n'a pas été modifié depuis",
                  "Les preuves de validité sont incluses dans le document : il reste vérifiable hors ligne, sans VinaSign."),
                 ("grille", [
                     [("carte", "Signature 1", [
                         ("Signée par", "Marie Côté"), ("Le", "10 mars 2027 à 14 h 31 (heure de l'Est)"),
                         ("Moyen d'identification", "Code à usage unique par SMS"),
                         ("Horodatée par", "VinaSign Time")], None, "succes")],
                     [("carte", "Cachet de l'organisation", [
                         ("Organisation", "Clinique Rivière-Claire"), ("Le", "10 mars 2027 à 14 h 32"),
                         ("Certificat émis par", "AC Signatures (VinaSign)"),
                         ("Validité à long terme", "Préservée jusqu'en 2037, renouvelée automatiquement")], None, "succes")],
                 ]),
                 ("details", "Rapport technique", True, [
                     ("tableau", ["Contrôle", "Résultat", "Détail"], [
                         ["Format", ("pastille", "succes", "Conforme"), "PAdES-B-LTA"],
                         ["Intégrité", ("pastille", "succes", "Intacte"), "SHA-256 du contenu signé"],
                         ["Chaîne de certification", ("pastille", "succes", "Valide"), "Racine VinaSign, liste v12"],
                         ["Statut à la signature", ("pastille", "succes", "Bon"), "Réponse OCSP incluse"],
                         ["Horodatage", ("pastille", "succes", "Valide"), "Politique 1.3.6.1.4.1.…"],
                     ])]),
                 ("boutons", [("Télécharger le rapport (PDF)", "principal"), ("Vérifier un autre document", "secondaire")]),
             ]},
            {"cle": "invalide", "nom": "document modifié",
             "description": "Résultat négatif : le document a été modifié après la signature ; ce qu'il faut faire "
                            "est dit en langage clair.",
             "blocs": [
                 ("titre", 1, "Résultat de la vérification", "contrat-de-service.pdf"),
                 ("bandeau", "erreur", "Ce document a été modifié après sa signature",
                  "Le contenu ne correspond plus à ce qui a été signé le 10 mars 2027. Ne vous y fiez pas : demandez "
                  "l'original à l'expéditeur."),
                 ("details", "Rapport technique", False),
                 ("boutons", [("Vérifier un autre document", "principal")]),
             ]},
        ],
    },
    "08-ancres": {
        "titre": "Ancres de confiance", "gabarit": "public", "actif": "Ancres de confiance",
        "etats": [
            {"cle": "liste", "nom": "ancres publiées",
             "description": "Dépôt public : certificats d'AC avec empreintes, CRL, politiques versionnées et marche à "
                            "suivre pour installer la racine VinaSign.",
             "blocs": [
                 ("titre", 1, "Ancres de confiance VinaSign", "Certificats, listes de révocation et politiques de "
                                                                "l'infrastructure à clés publiques de Vina."),
                 ("tableau", ["Certificat", "Empreinte SHA-256", "Valide jusqu'au", "Télécharger"], [
                     ["Racine VinaSign 2026", ("code", "3A:9F:C1:…:0D:7E"), "2046-12-18", ("lien", "racine-2026.cer")],
                     ["AC Signatures", ("code", "B4:11:02:…:9A:C3"), "2036-12-18", ("lien", "ac-signatures.cer")],
                     ["AC Infrastructure", ("code", "07:E2:5D:…:41:88"), "2036-12-18", ("lien", "ac-infrastructure.cer")],
                 ], "Comparez l'empreinte avec celle publiée dans le procès-verbal de cérémonie avant toute installation."),
                 ("grille", [
                     [("tableau", ["Liste de révocation", "Prochaine"], [
                         [("lien", "ac-signatures.crl"), "dans 5 h"],
                         [("lien", "ac-infrastructure.crl"), "dans 5 h"],
                         [("lien", "racine-2026.crl"), "2027-06-01"]])],
                     [("tableau", ["Politique", "Version"], [
                         [("lien", "Politique de certification (CP/CPS)"), "1.0 — 2027-05-28"],
                         [("lien", "Politique d'horodatage (TSP/TSPS)"), "1.0 — 2027-05-28"],
                         [("lien", "Procès-verbal de cérémonie de la racine"), "2027-05-20"]])],
                 ]),
                 ("details", "Installer la racine VinaSign dans Adobe Reader", False),
             ]},
        ],
    },
}
