# language: fr
@serveur @acces @portail
Fonctionnalité: Utilisateurs du portail
  L'administrateur de la plateforme invite le premier administrateur d'une organisation ; celui-ci invite, modifie et
  désactive les siens. À chaque requête, l'identité attestée par le fournisseur OIDC est liée à son compte et ne reçoit
  que les rôles permis : un rôle exigeant la MFA n'est accordé qu'avec une MFA attestée.
  Cas d'usage : GererUtilisateurs, AuthentifierUtilisateur.

  Contexte:
    Étant donné l'organisation "Clinique" créée au portail par un administrateur de la plateforme inscrit par l'exploitation
    Et la plateforme a invité "Admin" comme premier administrateur de l'organisation

  @VS-014
  Scénario: L'administrateur invité se lie à sa première connexion et agit pour son organisation
    Quand "Admin" se connecte au portail
    Alors la réponse a le statut 200
    Et "Admin" agit pour l'organisation avec le rôle d'administration, sous un acteur opaque
    Quand "Admin" invite "Prép" au rôle de portée organisation sans exigence de MFA
    Alors la réponse a le statut 201
    Quand "Admin" liste les utilisateurs du portail
    Alors la liste des utilisateurs ne contient que "Admin" et "Prép"
    Et "Prép" a le rôle de portée organisation sans exigence de MFA

  @VS-014
  Scénario: Sans MFA attestée, le rôle d'administration n'est pas accordé
    Quand "Admin" se connecte au portail sans authentification multifacteur
    Alors aucun rôle n'est accordé
    Quand "Admin" liste les utilisateurs du portail sans authentification multifacteur
    Alors la réponse a le statut 403
    Quand "Admin" liste les utilisateurs du portail avec une clé matérielle
    Alors la réponse a le statut 200

  @VS-014
  Scénario: Une identité inconnue, non attestée ou d'un autre émetteur est refusée
    Quand une personne inconnue de VinaSign se connecte au portail
    Alors la réponse a le statut 401
    Quand quelqu'un se connecte avec le courriel de "Admin", non attesté par le fournisseur
    Alors la réponse a le statut 401
    Quand "Admin" présente un jeton d'un autre émetteur
    Alors la réponse a le statut 401
    Quand "Admin" présente un jeton destiné à une autre audience
    Alors la réponse a le statut 401

  @VS-014
  Scénario: Une identité déjà liée ne peut pas être reprise par un autre sujet
    Étant donné "Admin" se connecte au portail
    Quand quelqu'un d'autre se connecte avec le courriel de "Admin"
    Alors la réponse a le statut 401

  @VS-014
  Scénario: Rôles modifiés, désactivation et audit
    Étant donné "Admin" a invité "Auditeur" au rôle de portée organisation sans exigence de MFA
    Quand "Admin" attribue à "Auditeur" le rôle de portée plateforme
    Alors la réponse a le statut 422
    Et le type de problème rendu est "role-non-attribuable"
    Quand "Admin" attribue à "Auditeur" l'autre rôle de portée organisation sans exigence de MFA
    Alors la réponse a le statut 200
    Et "Auditeur" a désormais l'autre rôle de portée organisation sans exigence de MFA
    Quand "Admin" désactive "Auditeur"
    Alors la réponse a le statut 200
    Quand "Auditeur" se connecte au portail
    Alors la réponse a le statut 401
    Quand "Admin" désactive "Auditeur"
    Alors la réponse a le statut 409
    Et l'invitation, le changement de rôle et la désactivation de "Auditeur" sont consignés au journal d'audit, dans cet ordre

  @VS-014
  Scénario: Les saisies invalides et les doublons sont refusés
    Quand la plateforme invite "Admin" comme premier administrateur de l'organisation
    Alors la réponse a le statut 409
    Quand "Admin" invite une adresse qui n'est pas un courriel
    Alors la réponse a le statut 400
    Quand "Admin" invite "X" à un rôle absent du référentiel
    Alors la réponse a le statut 422
    Quand "Admin" modifie les rôles d'un utilisateur inconnu
    Alors la réponse a le statut 404
    Quand la plateforme invite un administrateur dans une organisation inconnue
    Alors la réponse a le statut 409
    Quand "Admin" tente d'inviter un administrateur de l'organisation
    Alors la réponse a le statut 403

  @VS-014 @VS-010
  Scénario: La suspension de l'organisation coupe aussi ses utilisateurs
    Quand "Admin" liste les utilisateurs du portail
    Alors la réponse a le statut 200
    Quand la plateforme suspend l'organisation
    Et "Admin" liste les utilisateurs du portail
    Alors la réponse a le statut 403
    Et le type de problème rendu est "organisation-suspendue"
