package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/** Demande d'horodatage RFC 3161 lue par l'adaptateur du protocole, sans ASN.1. */
public record DemandeHorodatage(String algorithmeOid, byte[] empreinte, Optional<BigInteger> nonce, boolean certificatDemande,
                                Optional<String> politiqueDemandee, boolean avecExtensions) {

    public DemandeHorodatage {
        Objects.requireNonNull(algorithmeOid, "algorithme");
        Objects.requireNonNull(nonce, "nonce");
        Objects.requireNonNull(politiqueDemandee, "politique demandée");
        empreinte = Objects.requireNonNull(empreinte, "empreinte").clone();
    }

    @Override
    public byte[] empreinte() {
        return empreinte.clone();
    }

    @Override
    public boolean equals(Object autre) {
        return autre instanceof DemandeHorodatage d && algorithmeOid.equals(d.algorithmeOid) && Arrays.equals(empreinte, d.empreinte)
                && nonce.equals(d.nonce) && certificatDemande == d.certificatDemande
                && politiqueDemandee.equals(d.politiqueDemandee) && avecExtensions == d.avecExtensions;
    }

    @Override
    public int hashCode() {
        return Objects.hash(algorithmeOid, Arrays.hashCode(empreinte), nonce, certificatDemande, politiqueDemandee, avecExtensions);
    }

    @Override
    public String toString() {
        return "DemandeHorodatage[" + algorithmeOid + ", " + empreinte.length + " octets]";
    }
}
