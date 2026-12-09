package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeCertificat;
import java.util.Optional;

/** Une demande et, si elle a été approuvée et le certificat délivré, ce certificat. */
public record Dossier(DemandeCertificat demande, Optional<CertificatEmis> certificat) {
}
