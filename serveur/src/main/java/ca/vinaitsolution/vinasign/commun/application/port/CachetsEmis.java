package ca.vinaitsolution.vinasign.commun.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Optional;

/**
 * Cachet propre d'une organisation, émis par l'AC Vina et dont la clé reste dans le module de la plateforme (VS-171).
 * La signature s'en sert sans connaître le suivi des cachets ni le module : elle n'en reçoit qu'un moyen de signer une
 * empreinte et la chaîne à joindre.
 */
public interface CachetsEmis {

    /** Cachet en service de l'organisation : émis et non expiré ; vide si elle n'en a pas encore. */
    Optional<CachetEmis> de(IdentifiantOrganisation organisation);

    /** Clé d'un cachet émis : elle signe une empreinte dans le module, jamais un document, et ne s'exporte pas. */
    interface CachetEmis {

        /** Signature ECDSA P-256 (DER) d'une empreinte SHA-256 de 32 octets. */
        byte[] signerEmpreinte(byte[] sha256);

        /** Certificat du cachet en tête, puis les certificats de l'autorité émettrice. */
        List<X509Certificate> chaine();
    }
}
