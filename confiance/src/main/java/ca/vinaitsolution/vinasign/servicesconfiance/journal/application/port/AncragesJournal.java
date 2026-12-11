package ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Ancrage;
import java.util.List;
import java.util.Optional;

/** Jetons d'ancrage du journal (VS-155), conservés en ajout seulement comme le journal lui-même. */
public interface AncragesJournal {

    Optional<Ancrage> dernier();

    /** @throws AncrageDejaFait si ce rang est déjà ancré (autre instance, même tête) */
    void ajouter(Ancrage ancrage);

    /** Ancrages des rangs compris entre {@code premier} et {@code dernier} inclus, dans l'ordre des rangs. */
    List<Ancrage> entre(long premier, long dernier);

    final class AncrageDejaFait extends RuntimeException {
        public AncrageDejaFait(long rang, Throwable cause) {
            super("Rang " + rang + " du journal déjà ancré.", cause);
        }
    }
}
