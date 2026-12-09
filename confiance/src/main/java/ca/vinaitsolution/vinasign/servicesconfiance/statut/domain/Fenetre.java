package ca.vinaitsolution.vinasign.servicesconfiance.statut.domain;

import java.time.Instant;
import java.util.Objects;

/** thisUpdate et nextUpdate d'une réponse : le statut est garanti exact sur cette fenêtre. */
public record Fenetre(Instant debut, Instant fin) {

    public Fenetre {
        Objects.requireNonNull(debut, "début");
        Objects.requireNonNull(fin, "fin");
        if (!fin.isAfter(debut)) {
            throw new IllegalArgumentException("Fenêtre OCSP : la fin suit le début.");
        }
    }
}
