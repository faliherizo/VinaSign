package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;
import java.time.Instant;
import java.util.Optional;

/** Suivi de l'horloge de la TSA pour la supervision (VS-161) : dernier relevé et début de la sortie de tolérance en cours. */
public interface SuiviHorloge {

    /** Dernier relevé lu, quel que soit son âge ; vide si aucun relevé n'a été lu (ou horloge non surveillée). */
    Optional<ReleveSynchronisation> dernierReleve();

    /** Instant où l'horloge a quitté la tolérance, tant qu'elle n'y est pas revenue. */
    Optional<Instant> horsToleranceDepuis();
}
