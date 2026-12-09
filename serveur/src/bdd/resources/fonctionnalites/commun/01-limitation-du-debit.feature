# language: fr
@serveur @commun
Fonctionnalité: Limitation du débit par le plan de l'organisation
  Chaque application a son seau, dont la capacité par minute vient du plan de son organisation (référentiel plan) ;
  au-delà, la requête est refusée avec le délai d'attente, et chaque issue est comptée.
  Cas d'usage : LimiterDebit.

  @VS-015
  Scénario: Une application est limitée par le plan de son organisation, et comptée
    Étant donné l'application d'envoi de "Clinique A"
    Et l'organisation de l'application d'envoi a un plan de 2 requêtes par minute
    Quand l'application d'envoi épuise le débit de son plan
    Alors toutes ses requêtes ont été acceptées
    Et sa requête suivante est refusée, avec le délai d'attente d'un jeton du seau
    Et les requêtes acceptées et limitées de l'application d'envoi sont comptées
    Et une autre application de la même organisation garde son propre seau
