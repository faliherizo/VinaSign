package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.util.Objects;

/**
 * Motif de révocation du référentiel : son code, la valeur CRLReason qu'il porte (RFC 5280 § 5.3.1) et s'il exige la
 * date de compromission présumée (attribut du référentiel, jamais une condition écrite dans le code ni l'interface).
 */
public record MotifRevocation(String code, int codeCrl, boolean exigeDateCompromission) {

    public MotifRevocation {
        Objects.requireNonNull(code, "code");
    }

    /** Motif sans date de compromission. */
    public MotifRevocation(String code, int codeCrl) {
        this(code, codeCrl, false);
    }

    public boolean estUneSuspension() {
        return codeCrl == PolitiqueRevocation.SUSPENSION;
    }
}
