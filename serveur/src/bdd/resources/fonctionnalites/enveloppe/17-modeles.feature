# language: fr
@serveur @enveloppe
Fonctionnalité: Modèles d'enveloppe
  Un préparateur, ou une application qui en a la portée, enregistre les modèles de son organisation : mode, rôles et
  champs réutilisables. Réviser un modèle ajoute une version sans toucher aux précédentes ; une enveloppe se prépare
  d'une version, la dernière par défaut, en nommant la personne qui tient chaque rôle.
  Cas d'usage : EnregistrerModele, ConsulterModeles, CreerEnveloppeDepuisModele.

  Contexte:
    Étant donné "Paule", utilisateur des enveloppes de "Clinique A" au rôle "preparateur"
    Et "Paule" a enregistré le modèle "Contrat d'embauche" aux rôles "employe" puis "gestionnaire", chacun avec sa signature

  @VS-062
  Scénario: Le préparateur prépare une enveloppe avec un modèle
    Quand "Paule" crée une enveloppe du modèle "Contrat d'embauche" pour "Alice" comme "employe" et "Bruno" comme "gestionnaire"
    Alors la réponse a le statut 201
    Et l'enveloppe est au statut "brouillon"
    Et les signataires de l'enveloppe sont "Alice" puis "Bruno", dans l'ordre des rôles
    Et chaque signataire de l'enveloppe a le champ de signature de son rôle
    Et le journal de l'enveloppe relate dans l'ordre "enveloppe-creee, signataires-definis, champs-definis, modele-applique"
    Et le journal de l'enveloppe consigne la version 1 du modèle appliqué

  @VS-062
  Scénario: Réviser un modèle ajoute une version ; la précédente reste applicable
    Quand "Paule" révise le modèle "Contrat d'embauche" pour ne garder que le rôle "employe"
    Alors la réponse a le statut 200
    Et le modèle "Contrat d'embauche" est à la version 2, la version 1 restant consultable
    Et la liste des modèles de "Paule" ne montre que la version 2 du modèle "Contrat d'embauche"
    Quand "Paule" crée une enveloppe de la version 1 du modèle "Contrat d'embauche" pour "Alice" comme "employe" et "Bruno" comme "gestionnaire"
    Alors la réponse a le statut 201
    Et le journal de l'enveloppe consigne la version 1 du modèle appliqué
    Quand "Paule" consulte la version 9 du modèle "Contrat d'embauche"
    Alors la réponse a le statut 404
    Et l'API des enveloppes refuse avec le motif "modele-introuvable"

  @VS-062
  Scénario: Deux révisions simultanées ne s'écrasent pas
    Quand deux révisions simultanées du modèle "Contrat d'embauche" visent la même version
    Alors le modèle "Contrat d'embauche" est à la version 2, la version 1 restant consultable

  @VS-062
  Scénario: Chaque rôle reçoit exactement une personne
    Quand "Paule" crée une enveloppe du modèle "Contrat d'embauche" pour "Alice" comme "employe" seulement
    Alors la réponse a le statut 422
    Et l'API des enveloppes refuse avec le motif "role-sans-signataire"
    Quand "Paule" crée une enveloppe du modèle "Contrat d'embauche" pour "Alice" comme "employe" et "Bruno" comme "employe"
    Alors l'API des enveloppes refuse avec le motif "role-en-double"
    Quand "Paule" crée une enveloppe du modèle "Contrat d'embauche" pour "Alice" comme "employe" et "Bruno" comme "directeur"
    Alors l'API des enveloppes refuse avec le motif "role-inconnu"

  @VS-062
  Scénario: Un modèle mal formé est refusé
    Quand "Paule" enregistre un modèle dont un champ vise le rôle absent "temoin"
    Alors la réponse a le statut 422
    Et l'API des enveloppes refuse avec le motif "role-inconnu"
    Quand "Paule" enregistre un modèle dont deux rôles portent le code "employe"
    Alors l'API des enveloppes refuse avec le motif "modele-invalide"
    Quand "Paule" enregistre un modèle dont le type de signataire est absent du référentiel
    Alors l'API des enveloppes refuse avec le motif "valeur-referentiel-inconnue"

  @VS-062
  Scénario: Les modèles d'une organisation restent invisibles des autres ; l'auditeur les lit sans les modifier
    Étant donné "Bob", utilisateur des enveloppes de "Clinique B" au rôle "preparateur"
    Et "Marc", utilisateur des enveloppes de "Clinique A" au rôle "auditeur"
    Quand "Bob" consulte le modèle "Contrat d'embauche"
    Alors la réponse a le statut 404
    Et "Bob" ne voit aucun modèle
    Quand "Bob" crée une enveloppe du modèle "Contrat d'embauche" pour "Alice" comme "employe" et "Bruno" comme "gestionnaire"
    Alors la réponse a le statut 404
    Quand "Bob" révise le modèle "Contrat d'embauche" pour ne garder que le rôle "employe"
    Alors la réponse a le statut 404
    Quand "Marc" consulte le modèle "Contrat d'embauche"
    Alors la réponse a le statut 200
    Quand "Marc" révise le modèle "Contrat d'embauche" pour ne garder que le rôle "employe"
    Alors la réponse a le statut 403

  @VS-062
  Scénario: Une application gère ses modèles avec la portée dédiée, et les applique si elle crée des enveloppes
    Étant donné "Gabarits", une application de "Clinique A" qui n'a que la portée d'enveloppe "modeles-gerer"
    Et "RH", une application de "Clinique A" qui gère des enveloppes
    Quand "Gabarits" enregistre le modèle "Avenant" au rôle "employe"
    Alors la réponse a le statut 201
    Quand "Gabarits" crée une enveloppe du modèle "Avenant" pour "Alice" comme "employe" seulement
    Alors la réponse a le statut 403
    Quand "RH" crée une enveloppe du modèle "Avenant" pour "Alice" comme "employe" seulement
    Alors la réponse a le statut 201
    Quand "RH" enregistre le modèle "Autre" au rôle "employe"
    Alors la réponse a le statut 403
