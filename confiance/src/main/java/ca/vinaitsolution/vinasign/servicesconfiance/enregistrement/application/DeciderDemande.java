package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.AutoriteDeCertification;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.CertificatEmis;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.DemandesCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.JournalEnregistrement;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.MotifsDeRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.MotifRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;
import java.time.Clock;
import java.util.UUID;

/**
 * Décision de l'opérateur d'enregistrement (VS-172). L'approbation est d'abord inscrite (une seule décision l'emporte),
 * puis le certificat émis ; si l'émission échoue, la demande revient en attente plutôt que de rester approuvée sans
 * certificat. Un refus exige un motif actif du référentiel.
 */
public class DeciderDemande {

    private final DemandesCertificat demandes;
    private final AutoriteDeCertification autorite;
    private final MotifsDeRefus motifs;
    private final Traces traces;

    public DeciderDemande(DemandesCertificat demandes, AutoriteDeCertification autorite, MotifsDeRefus motifs, Traces traces) {
        this.demandes = demandes;
        this.autorite = autorite;
        this.motifs = motifs;
        this.traces = traces;
    }

    /** Journal et horloge. */
    public record Traces(JournalEnregistrement journal, Clock horloge) {
    }

    public CertificatEmis approuver(UUID id, Operateur approbateur) {
        DemandeCertificat approuvee = demande(id).approuver(approbateur, traces.horloge().instant());
        demandes.decider(approuvee);
        CertificatEmis certificat;
        try {
            certificat = autorite.emettre(approuvee.objet());
        } catch (RuntimeException echec) {
            demandes.annuler(approuvee);
            throw echec;
        }
        demandes.delivrer(id, certificat);
        traces.journal().approuvee(approuvee, certificat);
        return certificat;
    }

    public DemandeCertificat refuser(UUID id, Operateur approbateur, MotifRefus motif) {
        if (!motifs.actif(motif)) {
            throw new MotifInconnu();
        }
        DemandeCertificat refusee = demande(id).refuser(approbateur, motif, traces.horloge().instant());
        demandes.decider(refusee);
        traces.journal().refusee(refusee);
        return refusee;
    }

    private DemandeCertificat demande(UUID id) {
        return demandes.trouver(id).orElseThrow(DemandeIntrouvable::new).demande();
    }
}
