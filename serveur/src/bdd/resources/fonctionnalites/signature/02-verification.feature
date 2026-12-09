# language: fr
@serveur @signature @VS-036
Fonctionnalité: Vérification publique d'un document signé ou d'une empreinte
  Un tiers, sans compte, soumet un PDF signé ou une empreinte et sa signature CMS ; il reçoit un rapport qui dit si le
  document est intègre et à quel niveau. Rien n'est conservé.
  Cas d'usage : VerifierDocument.

  Scénario: Un PDF scellé par la plateforme est intègre
    Étant donné un PDF scellé par le cachet de la plateforme
    Quand un tiers sans compte vérifie ce PDF
    Alors le rapport de vérification dit le document intègre, au niveau "PAdES-B-B"

  Scénario: Un PDF modifié après son scellement n'est plus intègre
    Étant donné un PDF scellé par le cachet de la plateforme
    Et un octet couvert par le sceau du PDF est modifié
    Quand un tiers sans compte vérifie ce PDF
    Alors le rapport de vérification dit le document non intègre

  Scénario: Un PDF jamais signé n'est pas intègre
    Étant donné un PDF jamais signé
    Quand un tiers sans compte vérifie ce PDF
    Alors le rapport de vérification dit le document non intègre

  Scénario: Un fichier qui n'est pas un PDF est refusé
    Quand un tiers sans compte soumet à la vérification un fichier qui n'est pas un PDF
    Alors la réponse a le statut 400

  Scénario: Une empreinte signée par la plateforme se vérifie, mais pas contre un autre document
    Étant donné "Notes", une application qui fait signer des empreintes
    Et l'application conserve chez elle un document dont elle calcule l'empreinte SHA-256
    Et "Notes" a fait signer l'empreinte de son document
    Quand un tiers sans compte vérifie l'empreinte du document et sa signature
    Alors le rapport de vérification dit le document intègre, au niveau "CAdES-B-B"
    Quand un tiers sans compte vérifie cette signature contre l'empreinte d'un autre document
    Alors le rapport de vérification dit le document non intègre

  Plan du scénario: Une empreinte ou une signature illisible est refusée
    Quand un tiers sans compte vérifie l'empreinte "<empreinte>" avec la signature "<signature>"
    Alors la réponse a le statut 400

    Exemples:
      | empreinte                                                        | signature |
      | zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz | AAAA      |
      | aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa | %%%       |
