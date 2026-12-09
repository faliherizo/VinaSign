package ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure.bc;

import java.security.cert.X509Certificate;
import java.util.Objects;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;

/** Délégué OCSP d'une AC : son certificat (émis par l'AC), sa clé dans le module, et le certificat de l'AC. */
public record Repondeur(X509Certificate autorite, X509Certificate delegue, ClePkcs11 cle) {

    public Repondeur {
        Objects.requireNonNull(autorite, "certificat de l'AC");
        Objects.requireNonNull(delegue, "certificat du délégué");
        Objects.requireNonNull(cle, "clé du délégué");
    }
}
