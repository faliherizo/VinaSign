package ca.vinaitsolution.vinasign.servicesconfiance.incident.domain;

import java.util.Objects;
import java.util.Optional;

/**
 * Procédure du plan de compromission indiquée à l'ouverture d'un incident dont la cause est une clé (VS-206).
 *
 * @param section section du plan (« 3.2 »), absente si le plan entier s'applique
 * @param adresse lien vers la procédure, absent si l'adresse du plan n'est pas configurée
 */
public record ProcedureCompromission(Optional<String> section, Optional<String> adresse) {

    public ProcedureCompromission {
        Objects.requireNonNull(section, "section");
        Objects.requireNonNull(adresse, "adresse");
    }
}
