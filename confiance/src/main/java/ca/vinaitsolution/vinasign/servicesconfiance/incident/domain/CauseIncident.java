package ca.vinaitsolution.vinasign.servicesconfiance.incident.domain;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Cause d'un incident de sécurité, valeur active du référentiel {@code cause-incident-confiance} : son code, si elle
 * concerne une clé (le plan de compromission s'applique alors, VS-206) et la section du plan qui la traite. Le libellé
 * affiché vient du référentiel ; aucune cause ne s'écrit dans le code.
 *
 * @param section section du plan de compromission (« 3.2 »), absente si la cause ne concerne pas une clé ou si le plan
 *                entier s'applique
 */
public record CauseIncident(String code, boolean concerneUneCle, Optional<String> section) {

    private static final Pattern CODE = Pattern.compile("[a-z][a-z0-9-]{1,59}");
    private static final Pattern SECTION = Pattern.compile("\\d{1,2}(\\.\\d{1,2}){0,2}");

    public CauseIncident {
        Objects.requireNonNull(section, "section");
        if (code == null || !CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("Code de cause d'incident invalide.");
        }
        if (section.isPresent() && !SECTION.matcher(section.get()).matches()) {
            throw new IllegalArgumentException("Section du plan de compromission invalide : chiffres séparés par des points.");
        }
    }
}
