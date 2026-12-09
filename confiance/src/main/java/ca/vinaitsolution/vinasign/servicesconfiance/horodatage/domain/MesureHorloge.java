package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Lecture de l'horloge et, si elle est surveillée, l'écart mesuré à UTC (VS-161 : chrony et NTS). Un écart absent veut
 * dire « inconnu », jamais « nul ».
 */
public record MesureHorloge(Instant instant, Optional<Duration> ecart) {

    public MesureHorloge {
        Objects.requireNonNull(instant, "instant");
        Objects.requireNonNull(ecart, "écart");
    }
}
