package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Certificat tel que le registre le connaît (VS-174) : AC émettrice, numéro de série, profil, validité et révocation.
 * Le registre ne garde aucun sujet ; le titulaire, s'il est connu, vient de l'autorité d'enregistrement.
 */
public record FicheCertificat(String autorite, BigInteger numero, String profil, Instant debut, Instant fin,
                              Optional<Revocation> revocation) {

    public FicheCertificat {
        Objects.requireNonNull(autorite, "autorité");
        Objects.requireNonNull(numero, "numéro de série");
        Objects.requireNonNull(profil, "profil");
        Objects.requireNonNull(debut, "début");
        Objects.requireNonNull(fin, "fin");
        Objects.requireNonNull(revocation, "révocation");
    }

    /** @param codeCrl valeur CRLReason du motif (RFC 5280 § 5.3.1) */
    public record Revocation(Instant le, String motif, int codeCrl) {
        public Revocation {
            Objects.requireNonNull(le, "date de révocation");
            Objects.requireNonNull(motif, "motif");
        }
    }

    /**
     * Statut à cet instant. Une révocation définitive prime sur l'expiration (elle reste à connaître) ; une suspension
     * n'a plus de sens une fois le certificat expiré.
     */
    public StatutRegistre statut(Instant maintenant) {
        boolean suspendu = revocation.filter(r -> r.codeCrl() == PolitiqueRevocation.SUSPENSION).isPresent();
        if (revocation.isPresent() && !suspendu) {
            return StatutRegistre.REVOQUE;
        }
        if (!maintenant.isBefore(fin)) {
            return StatutRegistre.EXPIRE;
        }
        return suspendu ? StatutRegistre.SUSPENDU : StatutRegistre.VALIDE;
    }
}
