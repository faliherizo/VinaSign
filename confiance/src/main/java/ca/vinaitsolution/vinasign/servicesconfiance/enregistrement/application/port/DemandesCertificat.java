package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeCertificat;
import java.util.Optional;
import java.util.UUID;

/**
 * Demandes de certificat conservées. La décision s'inscrit sous condition que la demande soit encore en attente : de
 * deux décisions concurrentes, une seule l'emporte, l'autre reçoit {@link ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeDejaDecidee}.
 */
public interface DemandesCertificat {

    void enregistrer(DemandeCertificat demande);

    Optional<Dossier> trouver(UUID id);

    void decider(DemandeCertificat decidee);

    /** Remet en attente une demande approuvée dont le certificat n'a pas pu être émis. */
    void annuler(DemandeCertificat approuvee);

    void delivrer(UUID id, CertificatEmis certificat);
}
