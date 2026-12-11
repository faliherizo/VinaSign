package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.domain.Condensats;
import java.util.regex.Pattern;

/**
 * Identifiant d'une personne auprès des services de confiance : ils n'acceptent que {@code [a-z0-9][a-z0-9.-]{0,79}}.
 * Une référence conforme passe telle quelle ; une autre passe par son empreinte, toujours la même pour une même
 * personne, ce qui préserve la règle des deux personnes sans transmettre de renseignement personnel.
 */
public final class IdentifiantOperateur {

    private static final Pattern CONFORME = Pattern.compile("[a-z0-9][a-z0-9.-]{0,79}");

    private IdentifiantOperateur() {
    }

    public static String de(String reference) {
        return CONFORME.matcher(reference).matches() ? reference : "acteur-" + Condensats.sha256Hex(reference).substring(0, 40);
    }
}
