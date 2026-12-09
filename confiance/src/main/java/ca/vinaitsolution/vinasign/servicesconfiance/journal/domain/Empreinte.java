package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

/** Empreinte SHA-256 en hexadécimal minuscule (64 caractères). */
public record Empreinte(String hex) {

    private static final Pattern FORMAT = Pattern.compile("[0-9a-f]{64}");
    public static final Empreinte ORIGINE = new Empreinte("0".repeat(64));

    public Empreinte {
        Objects.requireNonNull(hex, "empreinte");
        if (!FORMAT.matcher(hex).matches()) {
            throw new IllegalArgumentException("Empreinte SHA-256 hexadécimale attendue.");
        }
    }

    public static Empreinte calculer(String canonique) {
        return new Empreinte(HexFormat.of().formatHex(condenseur("SHA-256").digest(canonique.getBytes(StandardCharsets.UTF_8))));
    }

    /** SHA-256 est exigé de toute JVM conforme ; son absence est une erreur d'environnement, pas un cas métier. */
    static MessageDigest condenseur(String algorithme) {
        try {
            return MessageDigest.getInstance(algorithme);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(algorithme + " indisponible", e);
        }
    }
}
