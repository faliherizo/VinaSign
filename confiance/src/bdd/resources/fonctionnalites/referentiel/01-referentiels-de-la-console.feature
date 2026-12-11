# language: fr
@confiance @referentiel @VS-174 @VS-161
Fonctionnalité: Référentiels de la console des services de confiance
  La console ne fige aucune liste : motifs de révocation, états des services et types d'opération viennent de la base,
  en français et en anglais, valeurs actives seulement, dans l'ordre déclaré. Route interne en mTLS.
  Cas d'usage : ConsulterReferentiel.

  Scénario: Les motifs de révocation disent lesquels exigent la date de compromission
    Quand la console lit le référentiel "motif-revocation"
    Alors la valeur "compromission-cle" porte le code CRL 1 et exige la date de compromission
    Et la valeur "remplace" porte le code CRL 4 et n'exige pas la date de compromission
    Et chaque valeur a un libellé et une description en français et en anglais

  Scénario: Une valeur ajoutée en base paraît sans redéploiement, une valeur désactivée disparaît
    Étant donné l'état de service "essai-bdd" est ajouté au référentiel en base
    Quand la console lit le référentiel "etat-service-confiance"
    Alors la valeur "essai-bdd" est servie
    Quand l'état de service "essai-bdd" est désactivé en base
    Et la console lit le référentiel "etat-service-confiance"
    Alors la valeur "essai-bdd" n'est plus servie

  Scénario: Les types d'opération du journal sont servis
    Quand la console lit le référentiel "type-operation-confiance"
    Alors la valeur "certificat-emis" est servie

  Scénario: Un référentiel inconnu n'existe pas
    Quand la console lit le référentiel "inexistant"
    Alors la console reçoit le statut 404 et le code "introuvable"
