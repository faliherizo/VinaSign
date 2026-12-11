package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Entrée d'une CRL : numéro de série, date de révocation, CRLReason (RFC 5280 § 5.3.1) et, pour une compromission, la
 * date présumée à laquelle la clé a cessé d'être sûre (invalidityDate, § 5.3.2).
 */
public record CertificatRevoque(BigInteger numero, Instant le, int raison, Optional<Instant> compromission) {

    public CertificatRevoque {
        Objects.requireNonNull(numero, "numéro de série");
        Objects.requireNonNull(le, "date de révocation");
        Objects.requireNonNull(compromission, "date de compromission");
    }

    /** Entrée sans date de compromission. */
    public CertificatRevoque(BigInteger numero, Instant le, int raison) {
        this(numero, le, raison, Optional.empty());
    }

    /** RFC 5280 § 5.3.1 : le motif « non spécifié » ne devrait pas être porté ; l'extension est alors omise. */
    public boolean porteUnMotif() {
        return raison != 0;
    }
}
