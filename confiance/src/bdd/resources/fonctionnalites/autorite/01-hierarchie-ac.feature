# language: fr
@VS-170 @autorite
Fonctionnalité: Hiérarchie d'AC Vina
  En tant qu'officier de sécurité,
  je veux que les AC en ligne de Vina émettent selon des profils conformes
  afin que les certificats de VinaSign se vérifient partout sans autorité tierce.

  Scénario: L'AC « Signatures » émet un certificat de TSA conforme
    Quand l'AC "signatures" émet un certificat de profil "tsa" pour "CN=VinaSign Time BDD,O=Vina IT Solution,C=CA"
    Alors le certificat se valide sous l'AC d'essai
    Et son usage étendu est l'horodatage seul, critique
    Et il porte les adresses de la CRL et du certificat de l'AC
    Et pkilint ne relève aucune erreur
    Et le journal consigne l'émission par "signatures" selon le profil "tsa", sans le sujet

  Scénario: Une AC émettrice ne peut pas créer d'AC subordonnée
    Quand l'AC "signatures" émet un certificat de profil "ac-emettrice" pour "CN=Sous AC,O=Vina IT Solution,C=CA"
    Alors l'émission est refusée : "longueur de chemin"
    Et aucune émission n'est consignée

  Scénario: La racine hors ligne n'est pas joignable par le service
    Quand l'AC "racine" émet un certificat de profil "tsa" pour "CN=VinaSign Time,O=Vina IT Solution,C=CA"
    Alors l'émission est refusée : "AC inconnu"
    Et aucune émission n'est consignée

  Scénario: Un profil absent de la configuration est refusé
    Quand l'AC "signatures" émet un certificat de profil "serveur-web" pour "CN=www,O=Vina IT Solution,C=CA"
    Alors l'émission est refusée : "profil inconnu"
    Et aucune émission n'est consignée
