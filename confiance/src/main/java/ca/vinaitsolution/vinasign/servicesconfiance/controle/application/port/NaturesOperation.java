package ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.NatureOperation;
import java.util.Optional;

/** Référentiel des natures d'opération sensible (rôle exigé, nombre de personnes, délai). */
public interface NaturesOperation {

    Optional<NatureOperation> active(String code);
}
