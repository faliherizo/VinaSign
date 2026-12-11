package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.SourceTemps;
import java.util.List;

/** Détail des sources de temps de l'hôte (VS-161 : chrony), source par source. Liste vide sans surveillance. */
public interface ObservationSources {

    /** @throws ReleveurSynchronisation.ReleveImpossible si l'état ne peut être lu */
    List<SourceTemps> sources();
}
