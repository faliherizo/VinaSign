package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Période pendant laquelle la clé d'une unité d'horodatage signe (VS-162, ETSI EN 319 421). Elle finit strictement
 * avant la fin de validité du certificat : le dernier jeton signé reste vérifiable au moins jusque-là, et aucun jeton
 * n'est jamais signé par une clé dont le certificat expire.
 *
 * @param unite       code de l'unité (configuration)
 * @param debut       début d'usage, au plus tôt le début de validité du certificat
 * @param finUsage    fin d'usage, exclue
 * @param finValidite fin de validité du certificat
 */
public record PeriodeUsageCle(String unite, Instant debut, Instant finUsage, Instant finValidite) {

    public PeriodeUsageCle {
        Objects.requireNonNull(unite, "unité");
        Objects.requireNonNull(debut, "début d'usage");
        Objects.requireNonNull(finUsage, "fin d'usage");
        Objects.requireNonNull(finValidite, "fin de validité");
        if (!debut.isBefore(finUsage)) {
            throw new IllegalArgumentException("Unité « " + unite + " » : période d'usage vide.");
        }
        if (!finUsage.isBefore(finValidite)) {
            throw new IllegalArgumentException("Unité « " + unite + " » : la période d'usage de la clé doit finir avant la fin "
                    + "de validité de son certificat.");
        }
    }

    /** Usage à partir du début de validité du certificat, pour la durée donnée. */
    public static PeriodeUsageCle depuisValidite(String unite, Instant debutValidite, Instant finValidite, Duration usage) {
        return new PeriodeUsageCle(unite, debutValidite, debutValidite.plus(usage), finValidite);
    }

    public boolean couvre(Instant instant) {
        return !instant.isBefore(debut) && instant.isBefore(finUsage);
    }
}
