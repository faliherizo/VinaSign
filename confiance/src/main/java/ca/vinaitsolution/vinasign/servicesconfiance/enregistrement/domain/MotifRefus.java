package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/** Code d'un motif de refus ; le libellé affiché vient du référentiel {@code motif_refus_enregistrement}. */
public record MotifRefus(String code) {

    private static final Pattern FORMAT = Pattern.compile("[a-z][a-z0-9-]{1,59}");

    public MotifRefus {
        Objects.requireNonNull(code, "motif");
        if (!FORMAT.matcher(code).matches()) {
            throw new IllegalArgumentException("Motif de refus : code du référentiel attendu.");
        }
    }
}
