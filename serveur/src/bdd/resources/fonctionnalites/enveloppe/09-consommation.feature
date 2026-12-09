# language: fr
@serveur @enveloppe @VS-120
Fonctionnalité: Consommation de l'organisation
  Une enveloppe compte une fois, à son premier envoi, pour toute l'organisation ; le relevé distingue les annulations
  avant et après envoi et s'exporte en CSV.
  Cas d'usage : ReleverConsommation.

  Contexte:
    Étant donné "RH", une application de "Clinique A" qui gère des enveloppes
    Et "Paie", une application de "Clinique A" qui gère des enveloppes
    Et "Ailleurs", une application de "Clinique B" qui gère des enveloppes

  Scénario: Les enveloppes envoyées par toutes les applications de l'organisation sont comptées, pas celles d'une autre
    Étant donné "RH" a envoyé une enveloppe en mode "empreinte" pour le signataire "Alice"
    Et "Paie" a envoyé une enveloppe en mode "empreinte" pour le signataire "Bruno"
    Et "Paie" a annulé l'enveloppe
    Et "RH" a créé une enveloppe en mode "empreinte"
    Et "RH" a annulé l'enveloppe
    Et "Ailleurs" a envoyé une enveloppe en mode "empreinte" pour le signataire "Chloé"
    Quand "RH" relève la consommation d'enveloppes du jour
    Alors la réponse a le statut 200
    Et le relevé compte 2 enveloppes envoyées, 1 annulée après envoi et 1 annulée avant envoi
    Et l'export CSV de la consommation du jour, par "RH", compte 2 enveloppes pour le mois

  Plan du scénario: Une période invalide est refusée
    Quand "RH" relève la consommation d'enveloppes du "<du>" au "<au>"
    Alors la réponse a le statut 422

    Exemples:
      | du         | au         |
      | 2026-02-01 | 2026-01-01 |
      | 2024-01-01 | 2026-01-01 |

  Scénario: Sans la portée de lecture, la consommation n'est pas relevée
    Étant donné "Écriture", une application de "Clinique A" qui n'a que la portée d'enveloppe "enveloppes-creer"
    Quand "Écriture" relève la consommation d'enveloppes du jour
    Alors la réponse a le statut 403
