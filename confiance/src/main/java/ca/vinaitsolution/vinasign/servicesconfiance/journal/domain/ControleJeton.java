package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.time.Instant;
import java.util.Objects;

/** Issue de la vérification d'un jeton : valide, à l'instant qu'il atteste, ou invalide pour un motif. */
public sealed interface ControleJeton {

    boolean valide();

    record Valide(Instant instant) implements ControleJeton {
        public Valide {
            Objects.requireNonNull(instant, "instant");
        }

        @Override
        public boolean valide() {
            return true;
        }
    }

    record Invalide(MotifJeton motif) implements ControleJeton {
        public Invalide {
            Objects.requireNonNull(motif, "motif");
        }

        @Override
        public boolean valide() {
            return false;
        }
    }
}
