# language: fr
@confiance @VS-155
Fonctionnalité: Ancrage du journal et export signé
  La tête de la chaîne est ancrée régulièrement par un jeton VinaSign Time, sans doublon si elle n'a pas bougé. L'export
  du journal porte ces jetons, la chaîne de la TSA et un sceau horodaté : il se vérifie hors de la console, et la route
  « vérifier un export » rend un verdict détaillé sans croire ce que l'export déclare.
  Cas d'usage : AncrerJournal, ExporterJournal, VerifierExport.

  Scénario: L'ancrage ne se répète pas tant que la tête n'a pas bougé
    Étant donné le service a consigné l'opération "certificat-emis" sur "certificat:1a" par "systeme"
    Et la tête du journal est ancrée par VinaSign Time
    Quand le service tente un nouvel ancrage
    Alors aucun jeton n'est ajouté et le dernier ancrage reste celui de la tête

  Scénario: L'export signé se vérifie sans VinaSign
    Étant donné le service a consigné l'opération "crl-publiee" sur "autorite:ac-signatures" par "systeme"
    Et la tête du journal est ancrée par VinaSign Time
    Quand l'auditeur exporte le journal signé depuis cette entrée
    Alors chaque jeton d'ancrage et le sceau se vérifient sans VinaSign

  Scénario: Un export signé déposé est jugé intègre
    Étant donné le service a consigné l'opération "certificat-emis" sur "certificat:1b" par "systeme"
    Et la tête du journal est ancrée par VinaSign Time
    Et l'auditeur exporte le journal signé depuis cette entrée
    Quand l'auditeur dépose cet export pour vérification
    Alors le verdict est "integre"

  Scénario: Un export altéré est jugé rompu au rang de l'entrée modifiée
    Étant donné le service a consigné l'opération "certificat-emis" sur "certificat:1c" par "systeme"
    Et la tête du journal est ancrée par VinaSign Time
    Et l'auditeur exporte le journal signé depuis cette entrée
    Quand l'auditeur dépose cet export après avoir altéré l'entrée consignée
    Alors le verdict est une rupture au rang de cette entrée
