package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.Identifiants;
import java.util.UUID;

/** Identifiants UUID v4 : imprévisibles, une demande ne se devine pas depuis une autre. */
public final class IdentifiantsAleatoires implements Identifiants {

    @Override
    public UUID suivant() {
        return UUID.randomUUID();
    }
}
