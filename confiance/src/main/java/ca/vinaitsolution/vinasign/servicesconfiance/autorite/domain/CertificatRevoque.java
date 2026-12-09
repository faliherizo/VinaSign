package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Objects;

/** Entrée d'une CRL : numéro de série, date de révocation et CRLReason (RFC 5280 § 5.3.1). */
public record CertificatRevoque(BigInteger numero, Instant le, int raison) {

    public CertificatRevoque {
        Objects.requireNonNull(numero, "numéro de série");
        Objects.requireNonNull(le, "date de révocation");
    }

    /** RFC 5280 § 5.3.1 : le motif « non spécifié » ne devrait pas être porté ; l'extension est alors omise. */
    public boolean porteUnMotif() {
        return raison != 0;
    }
}
