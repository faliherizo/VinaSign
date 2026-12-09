# language: fr
@serveur @organisation @notification @acces
Fonctionnalité: Inscription d'une organisation en libre-service
  Politique « production » : le demandeur confirme son courriel, prouve son domaine par un enregistrement TXT, puis
  l'administrateur de la plateforme valide ou refuse ; acceptée, la demande devient une organisation dont le demandeur
  est invité administrateur. Une demande déjà en attente ne produit rien de plus.
  Cas d'usage : InscrireOrganisation, ConfirmerInscription, InviterAdministrateurInscrit.

  @VS-122
  Scénario: Le domaine se prouve, puis la plateforme valide : l'organisation naît avec son administrateur
    Quand "rh" demande l'inscription de l'organisation "Clinique Nord" sans domaine
    Alors la réponse a le statut 422
    Quand "rh" demande l'inscription de l'organisation "Clinique Nord" pour son domaine, en "fr"
    Alors la réponse a le statut 202
    Et "rh" a reçu un seul lien de confirmation, au sujet du modèle "inscription" dans sa langue
    Quand "rh" consulte sa demande d'inscription
    Alors la demande d'inscription est à l'étape "courriel-a-confirmer"
    Quand "rh" confirme son courriel
    Alors la demande d'inscription est à l'étape "domaine-a-prouver"
    Et l'enregistrement DNS à publier est propre au domaine demandé
    Quand "rh" demande la vérification de son domaine
    Alors la réponse a le statut 409
    Et le type de problème rendu est "domaine-non-prouve"
    Étant donné l'enregistrement DNS demandé est publié
    Quand "rh" demande la vérification de son domaine
    Alors la demande d'inscription est à l'étape "a-valider"
    Et aucune organisation n'existe encore pour la demande de "rh"
    Et l'administrateur de la plateforme voit la demande de "rh" parmi celles à valider
    Quand l'administrateur de la plateforme valide la demande de "rh"
    Alors la demande d'inscription est à l'étape "acceptee"
    Et l'organisation demandée par "rh" existe, et "rh" en est invité administrateur
    Et le courriel de confirmation de "rh" appartient à l'organisation demandée

  @VS-122
  Scénario: La plateforme refuse une demande ; une demande inconnue est introuvable
    Étant donné "direction" a demandé l'inscription de l'organisation "Nord bis" pour son domaine, en "en"
    Et "direction" a reçu un seul lien de confirmation, au sujet du modèle "inscription" dans sa langue
    Et "direction" consulte sa demande d'inscription
    Quand l'administrateur de la plateforme refuse la demande de "direction", pour doublon
    Alors la demande d'inscription est à l'étape "refusee"
    Quand l'administrateur de la plateforme valide une demande inconnue
    Alors la réponse a le statut 404

  @VS-122
  Scénario: Seule la plateforme voit les demandes à valider
    Quand un appel sans rôle de plateforme liste les demandes à valider
    Alors la réponse a le statut 403

  @VS-122
  Scénario: Une demande déjà en attente ne multiplie pas les courriels
    Étant donné "rh" a demandé l'inscription de l'organisation "Clinique Est" pour son domaine, en "fr"
    Quand "rh" demande l'inscription de l'organisation "Clinique Est" pour son domaine, en "fr"
    Alors la réponse a le statut 202
    Et "rh" n'a reçu qu'un seul lien de confirmation

  @VS-122
  Scénario: Un lien expiré laisse refaire la demande
    Étant donné "rh" a demandé l'inscription de l'organisation "Lente" pour son domaine, en "fr"
    Et le lien de confirmation de "rh" a expiré
    Quand "rh" demande l'inscription de l'organisation "Lente" pour son domaine, en "fr"
    Alors la réponse a le statut 202
    Et "rh" a reçu un nouveau lien de confirmation et sa première demande est refusée

  @VS-122
  Scénario: Une langue hors référentiel ou un lien inconnu sont refusés
    Quand "rh" demande l'inscription dans une langue absente du référentiel
    Alors la réponse a le statut 400
    Quand on consulte une demande d'inscription avec un lien inconnu
    Alors la réponse a le statut 404
