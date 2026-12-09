package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Relevé de synchronisation de l'horloge à UTC (VS-161), tel que chrony le mesure : décalage courant de l'horloge
 * système, dispersion et délai cumulés jusqu'à la référence, et nombre de sources authentifiées (NTS) retenues.
 *
 * @param le                   instant du relevé
 * @param synchronisee         faux si chrony se déclare non synchronisé
 * @param decalage             décalage courant de l'horloge système à la référence (signé)
 * @param dispersionRacine     dispersion cumulée jusqu'à la référence
 * @param delaiRacine          délai aller-retour cumulé jusqu'à la référence
 * @param sourcesAuthentifiees sources NTS retenues par chrony pour la synchronisation
 */
public record ReleveSynchronisation(Instant le, boolean synchronisee, Duration decalage, Duration dispersionRacine,
                                    Duration delaiRacine, int sourcesAuthentifiees) {

    public ReleveSynchronisation {
        Objects.requireNonNull(le, "instant du relevé");
        Objects.requireNonNull(decalage, "décalage");
        Objects.requireNonNull(dispersionRacine, "dispersion");
        Objects.requireNonNull(delaiRacine, "délai");
        if (dispersionRacine.isNegative() || delaiRacine.isNegative() || sourcesAuthentifiees < 0) {
            throw new IllegalArgumentException("Dispersion, délai et nombre de sources ne sont jamais négatifs.");
        }
    }

    /**
     * Borne de l'erreur à UTC : |décalage| + dispersion + délai / 2. C'est la borne que la documentation de chrony
     * donne pour l'écart maximal de l'horloge à la référence ; elle est comparée à la tolérance de la politique.
     */
    public Duration borneErreur() {
        return decalage.abs().plus(dispersionRacine).plus(delaiRacine.dividedBy(2));
    }
}
