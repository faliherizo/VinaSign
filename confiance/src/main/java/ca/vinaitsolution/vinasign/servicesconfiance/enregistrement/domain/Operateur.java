package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Opérateur d'enregistrement, désigné par l'identifiant opaque que lui donne la plateforme qui l'a authentifié : jamais un
 * nom ni un courriel, pour qu'il puisse entrer tel quel au journal de confiance.
 */
public record Operateur(String identifiant) {

    private static final Pattern FORMAT = Pattern.compile("[a-z0-9][a-z0-9.-]{0,79}");

    public Operateur {
        Objects.requireNonNull(identifiant, "opérateur");
        if (!FORMAT.matcher(identifiant).matches()) {
            throw new IllegalArgumentException("Opérateur : identifiant opaque attendu (minuscules, chiffres, points, tirets).");
        }
    }

    /** Référence de journal de l'opérateur. */
    public String reference() {
        return "personnel:" + identifiant;
    }
}
