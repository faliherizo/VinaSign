package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.AttestationIdentite;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;

/** Trace au journal de confiance (VS-155) d'un certificat individuel émis sur identité vérifiée ; jamais le sujet. */
public interface JournalEmissionIndividuelle {

    void emis(Operateur demandeur, ObjetDemande objet, AttestationIdentite attestation, CertificatEmis certificat);
}
