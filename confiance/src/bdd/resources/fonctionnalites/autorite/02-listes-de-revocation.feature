# language: fr
@VS-181 @autorite
Fonctionnalité: Listes de révocation (CRL) des AC Vina
  En tant que vérificateur hors ligne ou en archivage,
  je veux télécharger la CRL de chaque AC Vina à l'adresse que portent ses certificats
  afin de connaître les révocations sans interroger le répondeur OCSP.

  Scénario: Un certificat révoqué paraît dans la CRL suivante, vérifiée par openssl
    Étant donné un certificat émis par l'AC "signatures" puis révoqué pour le motif "compromission-cle"
    Quand l'AC "signatures" publie sa CRL
    Et un vérificateur télécharge la CRL à l'adresse que porte ce certificat
    Alors openssl vérifie la signature de la CRL avec le certificat de l'AC
    Et la CRL liste ce certificat avec le motif "Key Compromise"

  Scénario: Chaque CRL publiée porte un numéro supérieur au précédent
    Quand l'AC "signatures" publie sa CRL
    Et l'AC "signatures" publie sa CRL
    Alors la CRL servie porte le numéro suivant celui de la publication précédente

  Scénario: Une AC sans CRL n'en sert aucune
    Quand un vérificateur télécharge la CRL de l'AC "inconnue"
    Alors le point de distribution répond 404
