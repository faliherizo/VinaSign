# language: fr
@serveur @chiffrement @VS-133
Fonctionnalité: Clé de données apportée par l'organisation
  L'administrateur de l'organisation désigne la clé qu'elle détient dans son coffre. Ses documents sont alors chiffrés
  sous une clé de données que cette clé enveloppe : la révoquer rend les documents illisibles sans les supprimer, la
  rétablir les rend lisibles. Changer de clé ré-enveloppe les clés de données sans réécrire les documents (VS-ADR-014).
  Cas d'usage : ConfigurerCleOrganisation, ChiffrerObjets.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes

  Scénario: Les documents sont chiffrés sous la clé de l'organisation et illisibles tant qu'elle est révoquée
    Quand l'administrateur de l'organisation de "RH" retient la clé "cle-a" de son coffre Azure
    Alors la réponse a le statut 200
    Et la clé de l'organisation de "RH" est en version 1
    Étant donné "RH" a créé une enveloppe en mode "document"
    Et "RH" a déposé et confirmé un PDF de 2 pages dans l'enveloppe
    Alors le document original est chiffré dans le stockage
    Quand "RH" télécharge la version "original" du document
    Alors le document téléchargé est, à l'octet près, le fichier déposé
    Quand l'organisation révoque la clé "cle-a" dans son coffre
    Et "RH" télécharge la version "original" du document
    Alors la réponse a le statut 423
    Et le refus nomme le problème "cle-organisation-revoquee"
    Quand l'organisation rétablit la clé "cle-a" dans son coffre
    Et "RH" télécharge la version "original" du document
    Alors le document téléchargé est, à l'octet près, le fichier déposé

  Scénario: Changer de clé ré-enveloppe les clés de données, sans réécrire les documents
    Étant donné l'administrateur de l'organisation de "RH" a retenu la clé "cle-b" de son coffre Azure
    Et "RH" a créé une enveloppe en mode "document"
    Et "RH" a déposé et confirmé un PDF de 2 pages dans l'enveloppe
    Quand l'administrateur de l'organisation de "RH" retient la clé "cle-c" de son coffre Azure
    Alors la clé de l'organisation de "RH" est en version 2
    Quand l'organisation révoque la clé "cle-b" dans son coffre
    Et "RH" télécharge la version "original" du document
    Alors le document téléchargé est, à l'octet près, le fichier déposé

  Scénario: Une clé que le coffre refuse, ou hors des coffres admis, n'est pas retenue
    Quand l'administrateur de l'organisation de "RH" retient la clé "refusee" de son coffre Azure
    Alors la réponse a le statut 422
    Et le refus nomme le problème "cle-organisation-inaccessible"
    Quand l'administrateur de l'organisation de "RH" retient la clé d'adresse "https://exemple.com/keys/cle" de son coffre Azure
    Alors la réponse a le statut 422
    Quand l'administrateur de l'organisation de "RH" consulte la clé de l'organisation
    Alors la réponse a le statut 404
    Quand "RH" tente de retenir une clé pour son organisation
    Alors la réponse a le statut 403
