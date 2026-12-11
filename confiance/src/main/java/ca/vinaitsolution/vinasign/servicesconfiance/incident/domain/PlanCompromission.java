package ca.vinaitsolution.vinasign.servicesconfiance.incident.domain;

import java.util.Objects;
import java.util.Optional;

/**
 * Plan de compromission de clé et de reprise (VS-206), désigné par son adresse de publication interne (configuration) ;
 * vide : le plan est cité par sa section seulement. Il ne s'applique qu'à une cause qui concerne une clé.
 */
public record PlanCompromission(String adresse) {

    public PlanCompromission {
        Objects.requireNonNull(adresse, "adresse du plan de compromission");
        adresse = adresse.strip();
    }

    /** Procédure à suivre pour cette cause : aucune si la cause ne concerne pas une clé. */
    public Optional<ProcedureCompromission> pour(CauseIncident cause) {
        if (!cause.concerneUneCle()) {
            return Optional.empty();
        }
        Optional<String> lien = adresse.isEmpty() ? Optional.empty()
                : Optional.of(cause.section().map(s -> adresse + "#procedure-" + s.replace('.', '-')).orElse(adresse));
        return Optional.of(new ProcedureCompromission(cause.section(), lien));
    }
}
