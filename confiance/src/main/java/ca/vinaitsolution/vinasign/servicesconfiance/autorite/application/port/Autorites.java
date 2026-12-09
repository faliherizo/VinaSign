package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AutoriteEmettrice;

/** AC dont ce service détient la clé, désignées par leur code de configuration. La racine hors ligne n'y figure pas. */
public interface Autorites {

    Optional<AutoriteEmettrice> trouver(String code);
}
