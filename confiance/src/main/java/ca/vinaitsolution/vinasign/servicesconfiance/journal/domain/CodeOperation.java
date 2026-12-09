package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Code d'une opération de confiance (certificat-emis, revocation-confirmee, configuration-modifiee…). Le libellé affiché
 * vient du référentiel {@code type-operation-confiance} ; le code seul est consigné et chaîné.
 */
public record CodeOperation(String valeur) {

    private static final Pattern FORMAT = Pattern.compile("[a-z][a-z0-9-]{1,59}");

    public CodeOperation {
        Objects.requireNonNull(valeur, "code d'opération");
        if (!FORMAT.matcher(valeur).matches()) {
            throw new IllegalArgumentException("Code d'opération invalide : minuscules, chiffres et tirets.");
        }
    }
}
