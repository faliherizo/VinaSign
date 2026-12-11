package ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.CauseIncident;
import java.util.Optional;

/** Causes d'incident du référentiel {@code cause-incident-confiance}, lues à chaque ouverture : une cause désactivée vaut aussitôt. */
public interface CausesIncident {

    Optional<CauseIncident> active(String code);
}
