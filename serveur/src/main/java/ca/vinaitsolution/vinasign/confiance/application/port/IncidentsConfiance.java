package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.IncidentConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OuvertureIncident;
import java.util.List;

/**
 * Incidents de sécurité tenus par les services de confiance (VS-206) : ils vérifient l'habilitation du déclarant, la
 * cause et le constat, consignent l'ouverture au journal et indiquent la procédure du plan de compromission.
 *
 * @throws ca.vinaitsolution.vinasign.confiance.domain.OperationConfianceRefusee pour chaque refus des services
 */
public interface IncidentsConfiance {

    /** @param declarant identifiant opaque de la personne authentifiée */
    IncidentConfiance ouvrir(OuvertureIncident ouverture, String declarant);

    /** Incidents non clos, plus récents d'abord. */
    List<IncidentConfiance> ouverts();
}
