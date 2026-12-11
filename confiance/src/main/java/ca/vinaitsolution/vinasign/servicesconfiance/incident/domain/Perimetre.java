package ca.vinaitsolution.vinasign.servicesconfiance.incident.domain;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Ce que l'incident touche : un site des services de confiance, une autorité, les deux ou aucun (incident général,
 * comme une rupture du journal). Des codes seulement, ceux que la supervision affiche.
 */
public record Perimetre(Optional<String> site, Optional<String> autorite) {

    private static final Pattern CODE = Pattern.compile("[a-z0-9][a-z0-9-]{0,59}");

    public Perimetre {
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(autorite, "autorité");
        if (!estUnCode(site) || !estUnCode(autorite)) {
            throw new IllegalArgumentException("Site ou autorité invalide : code attendu.");
        }
    }

    /** Une valeur absente ou blanche ne désigne rien. */
    public static Perimetre de(String site, String autorite) {
        return new Perimetre(present(site), present(autorite));
    }

    private static boolean estUnCode(Optional<String> valeur) {
        return valeur.isEmpty() || CODE.matcher(valeur.get()).matches();
    }

    private static Optional<String> present(String valeur) {
        return Optional.ofNullable(valeur).filter(v -> !v.isBlank());
    }
}
