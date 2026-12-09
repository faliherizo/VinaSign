package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.time.Instant;
import java.util.Objects;

/** Issue d'une demande : émettre un jeton à cet instant, ou le refuser pour un motif du protocole. */
public sealed interface Decision {

    record Emettre(Instant instant) implements Decision {
        public Emettre {
            Objects.requireNonNull(instant, "instant");
        }
    }

    record Refuser(MotifRefus motif) implements Decision {
        public Refuser {
            Objects.requireNonNull(motif, "motif");
        }
    }
}
