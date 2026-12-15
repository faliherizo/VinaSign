# VS-ADR-018 — VinaSign Time sur la démonstration, avec une autorité propre à clé logicielle

- **Statut** : Accepté
- **Date** : 2026-12-15
- **Précise** : [VS-ADR-010](VS-ADR-010-services-de-confiance-operes-par-vina.md)
- **Story** : VS-163

## Contexte et problème

- La démonstration OVH horodate par l'autorité « bac à sable ». Le service d'horodatage de Vina existe, testé, mais il
  n'était déployé nulle part.
- Sa hiérarchie réelle (racine hors ligne, AC subordonnées) naît en cérémonie, avec des officiants, des témoins et des
  HSM. Rien de cela n'existe encore.
- Sur le VPS, le compte de déploiement n'a pas les droits d'administration : chrony ne peut pas être installé sur l'hôte.

## Facteurs de décision

- Le vrai service, avec ses vrais refus : une heure non mesurée ne doit pas produire de jeton.
- Aucune confusion possible avec l'autorité de production.
- Le scellement ne doit pas s'arrêter si le service est indisponible.
- Un vérificateur externe doit pouvoir contrôler la révocation.

## Options envisagées

1. **Une autorité de démonstration en ligne, clé dans SoftHSM2 (retenue).** Elle émet le certificat d'horodatage et
   publie sa liste de révocation par le service lui-même.
2. **Simuler la cérémonie** avec l'outil de VS-154. Écarté : le procès-verbal attesterait des personnes absentes.
3. **Une racine et une AC subordonnée, comme en production.** Écarté : la liste de révocation de la racine serait à
   renouveler à la main, sans gain pour la démonstration.
4. **Tolérer une horloge non mesurée.** Écarté : la démonstration perdrait ce qui distingue VinaSign Time.

## Décision

- Une image `confiance-demonstration` ajoute SoftHSM2 à l'image du service. **L'image de production n'en dépend pas.**
- Les certificats portent « démonstration ». Les clés naissent sur le serveur, non extractibles, dans un volume.
- Un conteneur chrony **mesure** l'écart à UTC par des sources NTS, sans régler l'horloge, que `systemd-timesyncd`
  discipline. Au-delà de 100 ms, ou avec moins de trois sources authentifiées, la TSA refuse.
- L'autorité « bac à sable » reste en relais derrière VinaSign Time.
- `/tsa` n'est pas public. Seuls le certificat de l'autorité et sa liste de révocation le sont, en HTTP.

## Conséquences

- `/verifier` reconnaît ces horodatages, car l'autorité est sur la liste de confiance de la démonstration. Adobe Reader ne
  la connaît pas.
- Une clé logicielle et un seul site : ces jetons n'ont pas la valeur de ceux d'un service sous HSM.
- La politique d'horodatage utilise l'arc d'exemple de l'IANA tant que Vina n'a pas son numéro d'entreprise.
- Après un redémarrage, la TSA refuse une à deux minutes, le temps de retenir trois sources. Le relais sert alors.
- Perdre le volume `vinasign_confiance-etat` crée une nouvelle autorité. Les anciens jetons restent vérifiables, mais leur
  liste de révocation n'est plus publiée.
- À la mise en service de la hiérarchie réelle : retirer l'ancre (`ancre-demonstration.sh --vinasign-time --retirer`).
