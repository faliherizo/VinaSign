# language: fr
@serveur @confiance @VS-175
Fonctionnalité: Ancres de confiance publiées, consultables sans compte
  Tout destinataire d'un document signé récupère et authentifie la racine VinaSign, les listes de révocation et les
  politiques de l'ICP Vina, sans compte. La plateforme lit ce que le connecteur public des services de confiance publie
  et offre des liens vers leur adresse publique. Sans service de confiance relié, elle dit que les ancres ne sont pas
  encore publiées ; un service qui ne répond pas rend une indisponibilité, sans adresse interne.
  Cas d'usage : ConsulterAncresPubliees.

  Scénario: Les certificats, les CRL et les politiques publiés sont consultables avec leurs liens publics
    Étant donné des services de confiance qui publient leurs ancres à l'adresse publique "https://pki.exemple.ca"
    Quand un visiteur sans compte consulte les ancres de confiance
    Alors la réponse a le statut 200
    Et le certificat "racine" est publié avec son empreinte SHA-256 et le lien "https://pki.exemple.ca/ac/racine.cer"
    Et la liste de révocation de "signatures" annonce sa prochaine mise à jour
    Et la politique "pc-icp-vina" est publiée en version "1.0"

  Scénario: Sans service de confiance relié, les ancres ne sont pas encore publiées
    Étant donné aucun service de confiance relié à la plateforme
    Quand un visiteur sans compte consulte les ancres de confiance
    Alors la réponse a le statut 200
    Et les ancres sont annoncées comme non encore publiées

  Scénario: Un service de confiance qui ne répond pas rend une indisponibilité
    Étant donné des services de confiance qui ne répondent pas
    Quand un visiteur sans compte consulte les ancres de confiance
    Alors la réponse a le statut 503
    Et le problème rendu est de type "ancres-indisponibles"
