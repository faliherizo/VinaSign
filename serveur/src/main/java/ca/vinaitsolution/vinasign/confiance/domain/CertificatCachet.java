package ca.vinaitsolution.vinasign.confiance.domain;

import java.time.Instant;
import java.util.Objects;

/** Certificat délivré par l'AC Vina pour un cachet : numéro de série (hexadécimal), DER, fin de validité. */
public record CertificatCachet(String numero, byte[] der, Instant expireLe) {

    public CertificatCachet {
        if (numero == null || !numero.matches("[0-9a-f]{1,40}")) {
            throw new IllegalArgumentException("Numéro de certificat invalide.");
        }
        Objects.requireNonNull(expireLe, "expireLe");
        if (der == null || der.length == 0) {
            throw new IllegalArgumentException("Certificat vide.");
        }
        der = der.clone();
    }

    @Override
    public byte[] der() {
        return der.clone();
    }
}
