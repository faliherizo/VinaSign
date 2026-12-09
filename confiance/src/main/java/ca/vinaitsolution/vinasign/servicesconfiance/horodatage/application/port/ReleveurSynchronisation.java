package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;

/** Lit l'état de synchronisation de l'horloge de l'hôte (VS-161 : chrony). */
public interface ReleveurSynchronisation {

    /** @throws ReleveImpossible si l'état ne peut être lu : l'écart reste alors inconnu */
    ReleveSynchronisation relever();

    final class ReleveImpossible extends RuntimeException {
        public ReleveImpossible(String message) {
            super(message);
        }

        public ReleveImpossible(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
