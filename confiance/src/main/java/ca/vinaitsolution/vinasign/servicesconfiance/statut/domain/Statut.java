package ca.vinaitsolution.vinasign.servicesconfiance.statut.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Set;

/** Statut d'un certificat tel qu'OCSP le rend (RFC 6960 § 2.2). Un numéro jamais émis est « inconnu », jamais « bon ». */
public sealed interface Statut {

    record Bon() implements Statut {
    }

    record Inconnu() implements Statut {
    }

    /** @param raison CRLReason (RFC 5280 § 5.3.1) ; 7 n'est pas attribué, 8 (removeFromCRL) n'a pas de sens en OCSP */
    record Revoque(Instant le, int raison) implements Statut {

        private static final Set<Integer> RAISONS = Set.of(0, 1, 2, 3, 4, 5, 6, 9, 10);

        public Revoque {
            Objects.requireNonNull(le, "date de révocation");
            if (!RAISONS.contains(raison)) {
                throw new IllegalArgumentException("Raison de révocation hors RFC 5280 : " + raison + ".");
            }
        }
    }
}
