# language: fr
@serveur @signature @VS-165
Fonctionnalité: Horodatage des documents des applications clientes par VinaSign Time
  L'application transmet le SHA-256 de son document ; VinaSign Time rend un jeton RFC 3161 qui atteste cette empreinte,
  sans jamais recevoir le document. Chaque jeton compte dans l'usage du mois de l'organisation, base de la facturation,
  et le quota mensuel du plan est appliqué.
  Cas d'usage : HorodaterEmpreinte.

  Contexte:
    Étant donné "Archives", une application qui fait horodater des empreintes
    Et l'application conserve chez elle un document à horodater

  Scénario: Le jeton rendu atteste l'empreinte du document et compte dans l'usage du mois
    Quand "Archives" fait horodater l'empreinte de son document
    Alors la réponse a le statut 200
    Et le jeton RFC 3161 rendu atteste l'empreinte SHA-256 du document
    Et l'usage du mois de "Archives" compte 1 horodatage

  Scénario: Le quota mensuel du plan atteint, l'horodatage est refusé
    Étant donné le plan de "Archives" qui autorise 1 horodatage par mois
    Et "Archives" a fait horodater l'empreinte de son document
    Quand "Archives" fait horodater l'empreinte de son document
    Alors la réponse a le statut 403
    Et le problème rendu est de type "quota-horodatages-atteint"
    Et l'usage du mois de "Archives" compte 1 horodatage

  Scénario: Une autorité indisponible ne consomme pas le quota
    Étant donné une autorité d'horodatage indisponible
    Quand "Archives" fait horodater l'empreinte de son document
    Alors la réponse a le statut 503
    Et le problème rendu est de type "horodatage-indisponible"
    Et l'usage du mois de "Archives" compte 0 horodatage

  Scénario: Sans la portée d'horodatage, la demande est refusée
    Quand "Archives" fait horodater l'empreinte de son document avec un jeton sans la portée d'horodatage
    Alors la réponse a le statut 403

  Scénario: L'administrateur voit l'usage du mois ventilé par application, sous le nom de chaque application
    Quand "Archives" fait horodater l'empreinte de son document
    Et l'administrateur de l'organisation de "Archives" consulte l'usage d'horodatage du mois
    Alors la réponse a le statut 200
    Et l'usage attribue 1 horodatage à "Archives", sous son nom, avec l'instant de son dernier appel
