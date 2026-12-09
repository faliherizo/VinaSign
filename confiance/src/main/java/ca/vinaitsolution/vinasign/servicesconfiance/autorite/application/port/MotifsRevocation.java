package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.MotifRevocation;
import java.util.Optional;

/** Référentiel des motifs de révocation (table {@code motif_revocation_certificat}). */
public interface MotifsRevocation {

    Optional<MotifRevocation> actif(String code);

    /** Motif portant CRLReason certificateHold. */
    MotifRevocation suspension();
}
