# language: fr
@confiance @VS-154
Fonctionnalité: Cérémonie de clés outillée
  L'outil de cérémonie conduit un script : chaque étape est exécutée par une personne qui en tient le rôle, puis
  attestée par un témoin distinct. La clé de la racine est générée dans le module ; le procès-verbal, signé par cette
  clé, nomme les participants et l'empreinte de chaque produit. La production n'a lieu qu'après une répétition à blanc
  complète du même script sur SoftHSM2.

  Contexte:
    Étant donné le script de création de la racine, ses participants et un module SoftHSM2

  Scénario: La répétition à blanc produit la racine, l'AC Signatures et la CRL sous un procès-verbal signé
    Quand la répétition à blanc est conduite
    Alors la racine, l'AC Signatures et la CRL de la racine sont déposées et se vérifient sous la racine
    Et le procès-verbal est signé par la clé de la racine et nomme chaque participant

  Scénario: Un témoin qui se déclare exécutant est refusé, puis l'étape est attestée correctement
    Quand la répétition à blanc est conduite
    Alors la console a annoncé le refus « « temoin-1 » ne tient pas le rôle « maitre-de-ceremonie ». »

  Scénario: La production sans répétition est refusée
    Quand la production est lancée sans procès-verbal de répétition
    Alors la cérémonie est refusée : « La production exige --repetition=<procès-verbal>. »

  Scénario: La production sur la foi de la répétition du même script
    Étant donné une répétition à blanc conduite
    Quand la production est conduite avec le procès-verbal de cette répétition
    Alors le procès-verbal de production porte l'empreinte du script répété
