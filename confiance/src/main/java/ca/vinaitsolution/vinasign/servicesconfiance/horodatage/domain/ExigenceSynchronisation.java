package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Conditions sous lesquelles un relevé de synchronisation vaut mesure de l'écart à UTC (VS-161) : au moins trois
 * sources authentifiées indépendantes, et un relevé assez récent. Hors de ces conditions, l'écart est inconnu, et la
 * politique refuse d'émettre.
 *
 * @param sourcesMinimales sources NTS retenues exigées, jamais moins de trois
 * @param fraicheur        âge maximal du relevé
 */
public record ExigenceSynchronisation(int sourcesMinimales, Duration fraicheur) {

    /** Trois sources : une source fausse est mise en minorité par les deux autres. */
    public static final int SOURCES_INDEPENDANTES = 3;

    public ExigenceSynchronisation {
        Objects.requireNonNull(fraicheur, "fraîcheur");
        if (sourcesMinimales < SOURCES_INDEPENDANTES) {
            throw new IllegalArgumentException("Au moins " + SOURCES_INDEPENDANTES + " sources de temps authentifiées.");
        }
        if (fraicheur.isNegative() || fraicheur.isZero()) {
            throw new IllegalArgumentException("Fraîcheur du relevé strictement positive.");
        }
    }

    /** Écart à UTC que ce relevé établit à cet instant, ou rien s'il ne l'établit pas. */
    public Optional<Duration> ecart(ReleveSynchronisation releve, Instant maintenant) {
        if (!releve.synchronisee() || releve.sourcesAuthentifiees() < sourcesMinimales) {
            return Optional.empty();
        }
        Duration age = Duration.between(releve.le(), maintenant);
        if (age.isNegative() || age.compareTo(fraicheur) > 0) {
            return Optional.empty();
        }
        return Optional.of(releve.borneErreur());
    }
}
