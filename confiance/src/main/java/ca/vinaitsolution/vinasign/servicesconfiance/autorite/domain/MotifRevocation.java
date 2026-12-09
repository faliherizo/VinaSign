package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.util.Objects;

/** Motif de révocation du référentiel : son code et la valeur CRLReason qu'il porte (RFC 5280 § 5.3.1). */
public record MotifRevocation(String code, int codeCrl) {

    public MotifRevocation {
        Objects.requireNonNull(code, "code");
    }

    public boolean estUneSuspension() {
        return codeCrl == PolitiqueRevocation.SUSPENSION;
    }
}
