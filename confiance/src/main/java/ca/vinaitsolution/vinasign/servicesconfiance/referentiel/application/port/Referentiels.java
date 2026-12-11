package ca.vinaitsolution.vinasign.servicesconfiance.referentiel.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.domain.ValeurReferentiel;
import java.util.List;
import java.util.Optional;

/** Référentiels du service, par type (ex. {@code motif-revocation}). */
public interface Referentiels {

    /** Valeurs actives triées par ordre, ou rien si le type n'existe pas. */
    Optional<List<ValeurReferentiel>> actives(String type);
}
