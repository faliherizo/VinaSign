package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.util.Optional;

/** Documents de politique publiés (PC, DPC, politique d'horodatage), en PDF, par code. */
public interface PolitiquesPubliees {

    Optional<byte[]> document(String code);
}
