package ca.vinaitsolution.vinasign.confiance.domain;

import ca.vinaitsolution.vinasign.commun.domain.Acteur;
import java.time.Instant;
import java.util.Objects;

/** Une version de la liste : qui a ajouté ou retiré quelle ancre, quand, et pourquoi (code du référentiel). */
public record ModificationListe(long version, OperationListe operation, AncreDeConfiance ancre, String motif, Acteur acteur,
                                Instant le) {

    public ModificationListe {
        Objects.requireNonNull(operation, "opération");
        Objects.requireNonNull(ancre, "ancre");
        Objects.requireNonNull(motif, "motif");
        Objects.requireNonNull(acteur, "acteur");
        Objects.requireNonNull(le, "instant");
        if (version < 1) {
            throw new IllegalArgumentException("Version de liste : à partir de 1.");
        }
    }
}
