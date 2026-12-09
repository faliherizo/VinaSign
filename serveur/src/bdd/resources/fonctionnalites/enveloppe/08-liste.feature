# language: fr
@serveur @enveloppe @VS-064
Fonctionnalité: Liste des enveloppes
  Chacun liste son espace (l'application, ses enveloppes ; le portail, celles de son organisation) : les plus récentes
  d'abord, page par page sans doublon ni oubli, filtrées par statut ; curseur et limite sont validés.
  Cas d'usage : ListerEnveloppes.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "Paule", utilisateur des enveloppes de "Clinique A" au rôle "preparateur"
    Et "Marc", utilisateur des enveloppes de "Clinique A" au rôle "auditeur"

  Scénario: Le portail parcourt les enveloppes de son organisation page par page, sans doublon
    Étant donné "Paule" a créé 5 enveloppes en mode "empreinte"
    Et "RH" a créé une enveloppe en mode "empreinte"
    Quand "Marc" parcourt la liste des enveloppes par pages de 2
    Alors la liste parcourue tient en 3 pages
    Et la liste contient exactement les enveloppes de "Paule", les plus récentes d'abord

  Scénario: L'application ne liste que ses enveloppes, une autre organisation n'en voit aucune
    Étant donné "Paule" a créé une enveloppe en mode "empreinte"
    Et "RH" a créé une enveloppe en mode "empreinte"
    Et "Bob", utilisateur des enveloppes de "Clinique B" au rôle "preparateur"
    Quand "RH" liste les enveloppes ""
    Alors la liste contient seulement l'enveloppe courante
    Et la liste résume chaque enveloppe sans courriel de signataire
    Quand "Bob" liste les enveloppes ""
    Alors la liste ne contient aucune enveloppe

  Scénario: La liste se filtre par statut
    Étant donné "Paule" a créé une enveloppe en mode "empreinte"
    Et "Paule" a annulé l'enveloppe
    Quand "Paule" liste les enveloppes "?statut=annulee"
    Alors la liste contient seulement l'enveloppe courante
    Quand "Paule" liste les enveloppes "?statut=inconnu"
    Alors la liste ne contient aucune enveloppe

  Plan du scénario: Un paramètre de liste invalide est refusé
    Quand "Paule" liste les enveloppes "<parametres>"
    Alors la réponse a le statut 422

    Exemples:
      | parametres             |
      | ?limite=0              |
      | ?limite=101            |
      | ?apres=pas-un-curseur  |
      | ?statut=NON%20VALIDE   |

  Scénario: L'administrateur de l'organisation n'est pas lecteur des enveloppes
    Étant donné "Ada", utilisateur des enveloppes de "Clinique A" au rôle "administrateur-organisation"
    Quand "Ada" liste les enveloppes ""
    Alors la réponse a le statut 403
