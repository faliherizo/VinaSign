package ca.vinaitsolution.vinasign.commun.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentiteVerifiee;
import java.util.function.Function;

/**
 * Clé éphémère certifiée au nom d'un signataire vérifié (VS-173, VS-ADR-012), le temps d'un usage : elle est détruite
 * ensuite, que l'usage réussisse ou non. {@code SignaturePersonnelleRefusee.indisponible()} si l'émission est impossible.
 */
public interface CertificatsIndividuels {

    /** Clé vue de l'usage : son certificat (DER) et la signature ECDSA SHA-256 (DER) de données. */
    interface CleIndividuelle {
        byte[] certificat();

        byte[] signer(byte[] donnees);
    }

    /** @param sujet nom distinctif X.500 du certificat */
    <T> T avec(String sujet, IdentiteVerifiee identite, Function<CleIndividuelle, T> usage);
}
