package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeCertificat;

/** Trace au journal de confiance (VS-155) de chaque dépôt et de chaque décision ; jamais le sujet. */
public interface JournalEnregistrement {

    void deposee(DemandeCertificat demande);

    void approuvee(DemandeCertificat demande, CertificatEmis certificat);

    void refusee(DemandeCertificat demande);
}
