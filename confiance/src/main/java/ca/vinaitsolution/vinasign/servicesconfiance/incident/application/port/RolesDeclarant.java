package ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Declarant;
import java.util.Set;

/** Rôles actifs d'une personne auprès des services de confiance : codes du référentiel des rôles. */
public interface RolesDeclarant {

    Set<String> roles(Declarant declarant);
}
