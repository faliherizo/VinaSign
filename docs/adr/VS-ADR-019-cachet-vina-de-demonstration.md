# VS-ADR-019 — Cachet de la démonstration émis par une autorité Vina

- **Statut** : Accepté
- **Date** : 2026-12-15
- **Précise** : [VS-ADR-018](VS-ADR-018-vinasign-time-de-demonstration.md) ; ne remplace pas
  [VS-ADR-017](VS-ADR-017-cachet-d-une-autorite-externe.md)
- **Story** : VS-163

## Contexte et problème

- `/verifier` affichait « Signée par … Cachet électronique du bac à sable », y compris sur les contrats des applications
  clientes. La direction veut que les documents portent le nom de Vina, avec son propre certificat.
- La hiérarchie réelle (cérémonie, HSM) n'existe pas encore.

## Options envisagées

1. **Une seconde autorité de démonstration dans le service de confiance, qui émet le cachet (retenue).**
2. **Faire émettre le cachet par l'autorité de VinaSign Time.** Écarté : une autorité par usage, comme en production.
3. **Renommer les certificats du « bac à sable ».** Écarté : même autorité de test sous un autre nom.
4. **Attendre le certificat d'une autorité externe.** Reste prévu (VS-ADR-017) : c'est le seul qu'Adobe reconnaîtra.

## Décision

- L'autorité « Vina Signatures (démonstration) » émet un certificat au nom de Vina IT Solution, qui porte la mention
  « démonstration ». Elle publie sa liste de révocation.
- `cachet-vina.sh` contrôle, met l'autorité sur la liste de confiance, puis bascule. Retour par la même commande.

## Conséquences

- Les nouveaux documents sont signés et horodatés par Vina. Les anciens gardent leur cachet « bac à sable » : l'ancienne
  autorité reste publiée et de confiance.
- La clé de l'autorité est non extractible. **Celle du cachet est un fichier chiffré**, comme avant : le serveur refuse ce
  format en production.
- Adobe Reader ne reconnaît pas ce cachet. La confiance vient de `/verifier` ou de l'installation de l'autorité.
