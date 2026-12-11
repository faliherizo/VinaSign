package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Changement du statut d'un certificat, tel qu'il est inscrit au registre et consigné (VS-174) : motif (code du
 * référentiel, ou {@code levee-suspension}), instant du changement et date de compromission présumée s'il y en a une.
 */
public record ChangementStatut(String motif, Instant le, Optional<Instant> compromission) {

    public ChangementStatut {
        Objects.requireNonNull(motif, "motif");
        Objects.requireNonNull(le, "instant du changement");
        Objects.requireNonNull(compromission, "date de compromission");
    }
}
