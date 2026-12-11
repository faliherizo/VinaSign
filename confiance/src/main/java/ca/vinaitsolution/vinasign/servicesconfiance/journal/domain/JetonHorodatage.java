package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;

/** Jeton RFC 3161 émis par VinaSign Time (DER) et son instant ({@code genTime}), lu par l'adaptateur du protocole. */
public record JetonHorodatage(byte[] der, Instant instant) {

    public JetonHorodatage {
        Objects.requireNonNull(instant, "instant du jeton");
        der = Objects.requireNonNull(der, "jeton").clone();
        if (der.length == 0) {
            throw new IllegalArgumentException("Jeton d'horodatage vide.");
        }
    }

    @Override
    public byte[] der() {
        return der.clone();
    }

    @Override
    public boolean equals(Object autre) {
        return autre instanceof JetonHorodatage j && Arrays.equals(der, j.der) && instant.equals(j.instant);
    }

    @Override
    public int hashCode() {
        return Objects.hash(Arrays.hashCode(der), instant);
    }

    @Override
    public String toString() {
        return "JetonHorodatage[" + der.length + " octets, " + instant + "]";
    }
}
