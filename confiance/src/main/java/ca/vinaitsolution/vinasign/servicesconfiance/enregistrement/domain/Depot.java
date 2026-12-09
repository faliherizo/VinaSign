package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import java.time.Instant;
import java.util.Objects;

/** Qui a déposé la demande, et quand. */
public record Depot(Operateur demandeur, Instant le) {

    public Depot {
        Objects.requireNonNull(demandeur, "demandeur");
        Objects.requireNonNull(le, "date de dépôt");
    }
}
