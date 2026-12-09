# language: fr
@confiance @VS-155
Fonctionnalité: Journal des opérations de confiance
  Chaque opération de confiance est consignée dans une chaîne SHA-256, en ajout seulement, sans donnée personnelle ;
  un auditeur vérifie le journal ou un extrait sans faire confiance à VinaSign.

  Scénario: Une opération consignée prolonge la chaîne
    Étant donné la tête actuelle du journal
    Quand le service consigne l'opération "certificat-emis" sur "certificat:0a1b" par "systeme"
    Alors l'entrée est liée à l'ancienne tête
    Et le journal entier est vérifié intègre

  Scénario: Une entrée altérée est détectée à son rang
    Étant donné le service a consigné l'opération "revocation-confirmee" sur "certificat:0c" par "personnel:3f2a"
    Quand un extrait contenant cette entrée est altéré
    Alors la vérification de l'extrait signale une rupture au rang de cette entrée

  Scénario: La base refuse de modifier le journal
    Étant donné le service a consigné l'opération "cle-generee" sur "autorite:ac-signatures" par "systeme"
    Quand quelqu'un tente de modifier cette entrée en base
    Alors la base refuse : ajout seulement

  Scénario: L'export se vérifie sans VinaSign
    Étant donné le service a consigné l'opération "crl-publiee" sur "autorite:ac-signatures" par "systeme"
    Quand l'auditeur exporte le journal depuis cette entrée
    Alors chaque empreinte de l'export se recalcule depuis sa forme canonique

  Scénario: Une opération absente du référentiel est refusée
    Quand le service consigne l'opération "operation-inventee" sur "certificat:0a" par "systeme"
    Alors l'opération est refusée comme inconnue du référentiel

  Scénario: Une opération ajoutée au référentiel en base est acceptée sans redéploiement
    Étant donné l'opération "essai-bdd" est ajoutée au référentiel en base
    Quand le service consigne l'opération "essai-bdd" sur "certificat:0a" par "systeme"
    Alors l'entrée est consignée

  Scénario: Une donnée personnelle ne peut pas entrer au journal
    Quand le service consigne l'opération "certificat-emis" sur "certificat:0a" par "personnel:jean.dupont@clinique.ca"
    Alors l'opération est refusée sans recopier la valeur "dupont"
