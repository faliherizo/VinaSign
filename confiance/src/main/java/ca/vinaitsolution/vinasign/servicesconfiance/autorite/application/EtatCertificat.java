package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * État d'un certificat inscrit au registre, exposé aux autres contextes (statut OCSP, CRL) sans leur ouvrir la table.
 *
 * @param revocation absente tant que le certificat n'est pas révoqué
 */
public record EtatCertificat(Instant debut, Instant fin, Optional<Revocation> revocation) {

    public EtatCertificat {
        Objects.requireNonNull(debut, "début");
        Objects.requireNonNull(fin, "fin");
        Objects.requireNonNull(revocation, "révocation");
    }

    /** @param codeCrl valeur de CRLReason (RFC 5280 § 5.3.1), attribut du motif au référentiel */
    public record Revocation(Instant le, int codeCrl) {
        public Revocation {
            Objects.requireNonNull(le, "date de révocation");
        }
    }
}
