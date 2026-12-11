package ca.vinaitsolution.vinasign.servicesconfiance.incident.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Incident de sécurité des services de confiance (VS-155, VS-206) : interne à l'ICP, jamais publié de lui-même sur la
 * page d'état publique. Ouvert par une personne habilitée, il porte sa cause, son périmètre et son constat ; si la cause
 * concerne une clé, la procédure du plan de compromission à suivre y est fixée à l'ouverture.
 *
 * @param procedure procédure du plan de compromission, présente si et seulement si la cause concerne une clé
 */
public record Incident(UUID id, CauseIncident cause, Perimetre perimetre, DescriptionIncident description, Ouverture ouverture,
                       Optional<ProcedureCompromission> procedure) {

    /** Qui a ouvert l'incident, et quand. */
    public record Ouverture(Declarant par, Instant le) {
        public Ouverture {
            Objects.requireNonNull(par, "déclarant");
            Objects.requireNonNull(le, "instant d'ouverture");
        }
    }

    public Incident {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(cause, "cause");
        Objects.requireNonNull(perimetre, "périmètre");
        Objects.requireNonNull(description, "constat");
        Objects.requireNonNull(ouverture, "ouverture");
        Objects.requireNonNull(procedure, "procédure");
        if (procedure.isPresent() != cause.concerneUneCle()) {
            throw new IllegalArgumentException("La procédure du plan de compromission accompagne une cause qui concerne une clé, et elle seule.");
        }
    }

    public static Incident ouvrir(UUID id, CauseIncident cause, Perimetre perimetre, DescriptionIncident description, Ouverture ouverture,
                                  PlanCompromission plan) {
        return new Incident(id, cause, perimetre, description, ouverture, plan.pour(cause));
    }

    /** Référence au journal des opérations. */
    public String reference() {
        return "incident:" + id;
    }
}
