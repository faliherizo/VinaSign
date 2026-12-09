package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Référence technique consignée au journal de confiance : acteur ({@code personnel:<uuid>}, {@code client:<cn>},
 * {@code systeme}) ou objet ({@code certificat:<série hexadécimale>}, {@code autorite:<code>}, {@code configuration:<code>}).
 * Le format contraint exclut par construction un nom, un courriel ou toute autre donnée personnelle.
 */
public record Reference(String valeur) {

    private static final Pattern FORMAT = Pattern.compile("systeme|[a-z]+:[a-z0-9][a-z0-9.-]{0,79}");

    public Reference {
        Objects.requireNonNull(valeur, "référence");
        if (!FORMAT.matcher(valeur).matches()) {
            throw new ReferenceInvalide(valeur.length());
        }
    }

    /** Le refus ne recopie pas la valeur : elle pourrait être justement la donnée personnelle refusée. */
    public static final class ReferenceInvalide extends IllegalArgumentException {
        ReferenceInvalide(int longueur) {
            super("Référence de journal invalide (" + longueur + " caractères) : format type:identifiant attendu.");
        }
    }
}
