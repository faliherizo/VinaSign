package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.DemandesCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.Dossier;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.MotifsDeRefus;
import java.util.List;
import java.util.UUID;

/** Lecture d'une demande et des motifs de refus proposés à l'opérateur. */
public class ConsulterDemandes {

    private final DemandesCertificat demandes;
    private final MotifsDeRefus motifs;

    public ConsulterDemandes(DemandesCertificat demandes, MotifsDeRefus motifs) {
        this.demandes = demandes;
        this.motifs = motifs;
    }

    public Dossier dossier(UUID id) {
        return demandes.trouver(id).orElseThrow(DemandeIntrouvable::new);
    }

    public List<MotifsDeRefus.Libelle> motifs() {
        return motifs.actifs();
    }
}
