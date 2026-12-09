package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;

/** Trace de chaque CRL publiée au journal des opérations (VS-155). */
public interface JournalDesCrl {

    void publiee(String autorite, CrlPubliee crl);
}
