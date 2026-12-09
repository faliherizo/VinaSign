package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.util.List;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatRevoque;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;

/** Encode et signe une CRL v2 (RFC 5280 § 5) avec la clé de l'AC, dans le module. */
public interface FabriqueCrl {

    /** @return la CRL encodée en DER */
    byte[] signerCrl(String autorite, CrlPubliee crl, List<CertificatRevoque> revoques);
}
