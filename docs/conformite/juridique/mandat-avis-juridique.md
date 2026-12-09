# Mandat d'avis juridique — valeur probante et terminologie

| | |
|---|---|
| Version | 0.1 (projet, à transmettre au conseiller juridique) |
| Story | VS-205 (sprint C1, jalon T0 : conseiller mandaté) |
| Demandeur | Direction de Vina IT Solution |
| Hors périmètre | Chambre des notaires (actes notariés technologiques) ; droit européen au-delà de la terminologie |

## 1. Contexte à transmettre

VinaSign est une plateforme de signature électronique opérée au Québec par Vina IT Solution. Elle est utilisée par
les applications de Vina (contrats, soins virtuels), puis vendue en SaaS. Elle ne dépend d'aucun tiers pour la
confiance (VS-ADR-010) :

- AC émettrice Vina, clés dans des HSM appartenant à Vina ;
- horodatage RFC 3161 opéré par Vina (VinaSign Time) ;
- OCSP et CRL opérés par Vina ;
- conservation sous verrou WORM sur un stockage hébergé au Canada.

Trois niveaux sont produits :

1. une signature électronique simple, avec preuve d'intention et journal d'audit chaîné ;
2. un cachet électronique de l'organisation ;
3. une signature avancée par certificat individuel éphémère, émis après vérification d'identité (VS-ADR-012).

Documents joints :

- politiques CP, DPC, PH et DPH (`docs/conformite/politiques/`) ;
- EFVP (`docs/conformite/EFVP-VinaSign.md`) ;
- [glossaire](terminologie.md).

## 2. Questions

### Valeur probante (droit québécois et fédéral)

1. Pour chacun des trois niveaux, quelle présomption s'applique au document signé ? Considérer la LCCJTI (art. 5 à 7,
   intégrité ; art. 39, signature) et le C.c.Q. (art. 2827, 2838 à 2840). Quels éléments de preuve VinaSign doit-il
   conserver, et pendant combien de temps, pour qu'elle joue ?
2. Les articles 47 et suivants de la LCCJTI portent sur les certificats et les prestataires de services de
   certification. Vina IT Solution, qui émet des certificats pour ses clients, est-elle un prestataire au sens de
   la loi ? Quelles obligations en découlent (publication de la politique, responsabilité, assurance) ?
3. Pour les organisations sous juridiction fédérale, VinaSign peut-il se dire « signature électronique sécurisée »
   (LPRPDE, partie 2, et son règlement) ? Sinon, quel terme employer ?
4. Pour les documents de santé (Télésoin, SAD), la Loi sur les renseignements de santé et de services sociaux
   ajoute-t-elle des exigences de signature, de journalisation ou de conservation au-delà de l'EFVP ?

### Terminologie

5. Valider ou corriger le [glossaire](terminologie.md) : termes réservés, formulations admises, en français et en
   anglais.
6. À quelles conditions, et après quel événement (rapport WebTrust, inscription Adobe AATL), un terme réservé
   peut-il être employé ?
7. Comment rédiger l'avertissement du rapport de vérification publique (`/verifier`) quand la racine de Vina n'est
   pas connue du lecteur PDF du destinataire ?

### Responsabilité

8. Quelles limites de responsabilité, et quel plafond, les politiques CP et PH (section 9) et les conditions du
   SaaS peuvent-elles stipuler envers les organisations clientes, les signataires et les tiers qui se fient aux
   certificats ?
9. Faut-il une assurance responsabilité professionnelle propre à l'activité de certification ?

## 3. Livrable attendu et suites

- Un avis écrit, question par question.
- Les suites dans le dépôt :
  - glossaire passé en version 1.0 ;
  - motif de `TerminologieTest` (serveur) et de `PolitiquesRedigeesTest` (confiance) ajusté dans le même
    changement ;
  - section 9 des politiques mise à jour ;
  - VS-205 passée à « Livrée ».
- Le critère de T3 (« pas de communication avant qualification ») se lit selon cet avis.
