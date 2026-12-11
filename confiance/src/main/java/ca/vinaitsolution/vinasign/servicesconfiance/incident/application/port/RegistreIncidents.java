package ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Incident;
import java.util.List;

/** Incidents de sécurité conservés par le service. */
public interface RegistreIncidents {

    void ajouter(Incident incident);

    /** Incidents non clos, plus récents d'abord, au plus {@code limite}. */
    List<Incident> ouverts(int limite);
}
