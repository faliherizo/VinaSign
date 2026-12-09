# language: fr
@serveur @acces
Fonctionnalité: Applications clientes
  Un administrateur d'organisation enregistre une application ; elle s'authentifie par une assertion signée de sa clé
  privée (private_key_jwt) et reçoit un jeton limité à son organisation et à son environnement.
  Cas d'usage : EnregistrerApplication, GererApplication (rotation, révocation).

  Contexte:
    Étant donné une organisation active "Clinique A"

  @VS-011
  Scénario: L'application enregistrée obtient un jeton de son organisation et de son environnement
    Quand l'administrateur de "Clinique A" enregistre une application avec sa clé "rh"
    Alors la réponse a le statut 201
    Et la vue de l'application ne contient aucune clé
    Et l'application obtient un jeton avec la clé "rh"
    Et le jeton porte l'organisation "Clinique A" et l'environnement demandé
    Et l'enregistrement est tracé au journal d'audit de "Clinique A"

  @VS-011
  Scénario: Une application ne peut pas enregistrer d'application
    Quand une application de "Clinique A" tente d'enregistrer une application
    Alors la réponse a le statut 403

  @VS-011
  Scénario: Chaque organisation ne liste que ses applications
    Étant donné une organisation active "Clinique B"
    Et l'administrateur de "Clinique A" a enregistré une application avec sa clé "a"
    Et l'administrateur de "Clinique B" a enregistré une application avec sa clé "b"
    Quand l'administrateur de "Clinique A" liste ses applications
    Alors la liste contient l'application de la clé "a" et pas celle de la clé "b"

  @VS-013
  Scénario: Pendant une rotation les deux clés servent, puis seule la nouvelle
    Étant donné l'administrateur de "Clinique A" a enregistré une application avec sa clé "ancienne"
    Alors l'application n'obtient pas de jeton avec la clé "nouvelle"
    Quand l'administrateur de "Clinique A" publie les clés "ancienne, nouvelle"
    Alors l'application obtient un jeton avec la clé "ancienne"
    Et l'application obtient un jeton avec la clé "nouvelle"
    Quand l'administrateur de "Clinique A" publie les clés "nouvelle"
    Alors l'application n'obtient pas de jeton avec la clé "ancienne"
    Et l'application obtient un jeton avec la clé "nouvelle"

  @VS-013
  Scénario: Une rotation refuse trois clés et la clé d'une autre application
    Étant donné une organisation active "Clinique B"
    Et l'administrateur de "Clinique A" a enregistré une application avec sa clé "a"
    Et l'administrateur de "Clinique B" a enregistré une application avec sa clé "b"
    Quand l'administrateur de "Clinique A" publie les clés "a, c, d"
    Alors la réponse a le statut 422
    Quand l'administrateur de "Clinique A" publie les clés "a, b"
    Alors la réponse a le statut 409
    Quand l'administrateur de "Clinique B" publie pour l'application de "Clinique A" la clé "e"
    Alors la réponse a le statut 404
    Et l'application obtient un jeton avec la clé "a"

  @VS-014
  Scénario: Une révocation refuse aussitôt les jetons déjà émis et tout nouveau jeton
    Étant donné l'administrateur de "Clinique A" a enregistré une application avec sa clé "rh"
    Et l'application a obtenu un jeton avec la clé "rh"
    Quand l'administrateur de "Clinique A" révoque l'application
    Alors la réponse a le statut 200
    Et le jeton déjà émis est refusé comme « application-revoquee »
    Et l'application n'obtient pas de jeton avec la clé "rh"
    Quand l'administrateur de "Clinique A" révoque l'application
    Alors la réponse a le statut 409
