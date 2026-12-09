package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.time.Instant;
import java.util.List;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatRevoque;

/** Révocations à inscrire dans la CRL d'une AC. */
public interface RegistreDesRevocations {

    /** Certificats révoqués de l'AC encore valides à cet instant : un certificat expiré peut quitter la CRL (RFC 5280 § 3.3). */
    List<CertificatRevoque> revoques(String autorite, Instant maintenant);
}
