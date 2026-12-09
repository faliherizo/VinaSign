package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.time.Instant;
import java.util.Objects;

/** CRL d'une AC : numéro (extension cRLNumber, strictement croissant), thisUpdate et nextUpdate. */
public record CrlPubliee(long numero, Instant debut, Instant fin) {

    public CrlPubliee {
        Objects.requireNonNull(debut, "début");
        Objects.requireNonNull(fin, "fin");
        if (numero < 1) {
            throw new IllegalArgumentException("Numéro de CRL : à partir de 1.");
        }
        if (!fin.isAfter(debut)) {
            throw new IllegalArgumentException("CRL : nextUpdate suit thisUpdate.");
        }
    }
}
