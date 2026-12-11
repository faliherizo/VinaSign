package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.util.List;
import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiquePubliee;

/** Documents de politique publiés (PC, DPC, politique d'horodatage), en PDF, par code. */
public interface PolitiquesPubliees {

    Optional<byte[]> document(String code);

    /** Inventaire des documents publiés, pour la page publique des ancres (VS-175) ; dans un ordre quelconque. */
    List<PolitiquePubliee> inventaire();
}
