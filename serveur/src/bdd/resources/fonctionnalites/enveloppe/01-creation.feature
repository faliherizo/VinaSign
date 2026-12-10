# language: fr
@serveur @enveloppe
Fonctionnalité: Création d'une enveloppe
  Une application cliente, ou un préparateur au portail, crée une enveloppe en brouillon, désignée par une référence
  externe unique pour son espace et protégée par une clé d'idempotence ; le quota du plan de l'organisation s'applique.
  Cas d'usage : CreerEnveloppe.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes

  @VS-020
  Scénario: L'application crée une enveloppe en brouillon, consignée au journal
    Quand "RH" crée une enveloppe en mode "document"
    Alors la réponse a le statut 201
    Et l'enveloppe est au statut "brouillon"
    Et le journal de l'enveloppe relate dans l'ordre "enveloppe-creee"

  @VS-020
  Scénario: Une même clé d'idempotence rejoue la création sans seconde enveloppe ; une autre demande est refusée
    Étant donné "RH" a créé une enveloppe en mode "empreinte"
    Quand "RH" renvoie la même demande de création d'enveloppe avec la même clé d'idempotence
    Alors la réponse a le statut 201
    Et la réponse rejoue la création de l'enveloppe sans en créer une seconde
    Quand "RH" envoie une autre demande de création d'enveloppe avec la même clé d'idempotence
    Alors la réponse a le statut 422
    Et l'API des enveloppes refuse avec le motif "cle-idempotence-reutilisee"

  @VS-020
  Scénario: La référence externe est unique par application, pas par organisation
    Étant donné "RH" a créé une enveloppe en mode "empreinte"
    Et "Paie", une application de "Clinique A" qui gère des enveloppes
    Quand "RH" crée une enveloppe de même référence externe
    Alors la réponse a le statut 409
    Et l'API des enveloppes refuse avec le motif "reference-externe-deja-utilisee"
    Quand "Paie" crée une enveloppe de même référence externe
    Alors la réponse a le statut 201

  @VS-020
  Scénario: Sans clé d'idempotence, la création est refusée
    Quand "RH" crée une enveloppe en mode "empreinte" sans clé d'idempotence
    Alors la réponse a le statut 400

  @VS-064
  Scénario: Le préparateur du portail crée une enveloppe ; l'auditeur et l'administrateur ne le peuvent pas
    Étant donné "Paule", utilisateur des enveloppes de "Clinique A" au rôle "preparateur"
    Et "Marc", utilisateur des enveloppes de "Clinique A" au rôle "auditeur"
    Et "Ada", utilisateur des enveloppes de "Clinique A" au rôle "administrateur-organisation"
    Quand "Paule" crée une enveloppe en mode "empreinte"
    Alors la réponse a le statut 201
    Quand "Marc" crée une enveloppe en mode "empreinte"
    Alors la réponse a le statut 403
    Quand "Ada" crée une enveloppe en mode "empreinte"
    Alors la réponse a le statut 403

  @VS-064
  Scénario: Deux organisations utilisent la même référence au portail
    Étant donné "Paule", utilisateur des enveloppes de "Clinique A" au rôle "preparateur"
    Et "Bob", utilisateur des enveloppes de "Clinique B" au rôle "preparateur"
    Et "Paule" a créé une enveloppe en mode "empreinte"
    Quand "Bob" crée une enveloppe de même référence externe
    Alors la réponse a le statut 201

  @VS-120
  Scénario: Le quota mensuel du plan de l'organisation est appliqué
    Étant donné le plan de "Clinique A" n'admet qu'une enveloppe par mois
    Et "RH" a créé une enveloppe en mode "empreinte"
    Quand "RH" crée une enveloppe en mode "empreinte"
    Alors la réponse a le statut 403
    Et l'API des enveloppes refuse avec le motif "quota-enveloppes-atteint"

  @VS-157
  Scénario: L'enveloppe porte la juridiction qui choisira le fournisseur de confiance au scellement
    Quand "RH" crée une enveloppe en mode "document" pour la juridiction "ca-qc"
    Alors la réponse a le statut 201
    Et l'enveloppe relève de la juridiction "ca-qc"

  @VS-157
  Scénario: Sans juridiction, l'enveloppe relève de celle de la plateforme ; une juridiction inconnue est refusée
    Quand "RH" crée une enveloppe en mode "empreinte"
    Alors l'enveloppe relève de la juridiction de la plateforme
    Quand "RH" crée une enveloppe en mode "empreinte" pour une juridiction absente du référentiel
    Alors la réponse a le statut 422
    Et l'API des enveloppes refuse avec le motif "valeur-referentiel-inconnue"
