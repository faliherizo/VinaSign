package ca.vinaitsolution.vinasign.confiance.domain;

import java.time.Instant;
import java.util.Objects;

/** Certificat d'AC reconnu comme ancre par la liste de confiance VinaSign : DER, sujet et fin de validité. */
public record AncreDeConfiance(EmpreinteAncre empreinte, String sujet, Instant fin, byte[] certificat) {

    public AncreDeConfiance {
        Objects.requireNonNull(empreinte, "empreinte");
        Objects.requireNonNull(sujet, "sujet");
        Objects.requireNonNull(fin, "fin de validité");
        if (certificat == null || certificat.length == 0) {
            throw new IllegalArgumentException("Ancre sans certificat.");
        }
        certificat = certificat.clone();
    }

    @Override
    public byte[] certificat() {
        return certificat.clone();
    }
}
