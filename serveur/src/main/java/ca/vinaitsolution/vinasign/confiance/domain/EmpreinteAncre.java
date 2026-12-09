package ca.vinaitsolution.vinasign.confiance.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/** Empreinte SHA-256 du certificat d'une ancre, en hexadécimal minuscule : son identifiant dans la liste. */
public record EmpreinteAncre(String hex) {

    private static final Pattern FORMAT = Pattern.compile("[0-9a-f]{64}");

    public EmpreinteAncre {
        Objects.requireNonNull(hex, "empreinte");
        if (!FORMAT.matcher(hex).matches()) {
            throw new IllegalArgumentException("Empreinte SHA-256 hexadécimale (64 caractères minuscules) attendue.");
        }
    }
}
