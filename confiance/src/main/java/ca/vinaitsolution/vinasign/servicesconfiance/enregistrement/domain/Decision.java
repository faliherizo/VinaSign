package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/** Décision de l'opérateur d'enregistrement : une approbation n'a pas de motif, un refus en a toujours un. */
public record Decision(Operateur approbateur, Instant le, Optional<MotifRefus> motif) {

    public Decision {
        Objects.requireNonNull(approbateur, "approbateur");
        Objects.requireNonNull(le, "date de décision");
        Objects.requireNonNull(motif, "motif");
    }

    public EtatDemande issue() {
        return motif.isPresent() ? EtatDemande.REFUSEE : EtatDemande.APPROUVEE;
    }
}
