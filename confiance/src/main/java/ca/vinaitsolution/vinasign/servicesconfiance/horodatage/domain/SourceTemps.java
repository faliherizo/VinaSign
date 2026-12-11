package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Une source de temps de la TSA vue par chrony (VS-161) : son nom (adresse), si elle est authentifiée par NTS, son écart
 * mesuré à l'horloge locale, et son sort dans la sélection. Un écart absent veut dire « inconnu », jamais « nul ».
 */
public record SourceTemps(String nom, boolean nts, Optional<Duration> ecart, EtatSource etat) {

    public SourceTemps {
        Objects.requireNonNull(nom, "nom");
        Objects.requireNonNull(ecart, "écart");
        Objects.requireNonNull(etat, "état");
    }

    /** Protocole affiché : NTS si la source est authentifiée, NTP sinon. */
    public String protocole() {
        return nts ? "NTS" : "NTP";
    }
}
