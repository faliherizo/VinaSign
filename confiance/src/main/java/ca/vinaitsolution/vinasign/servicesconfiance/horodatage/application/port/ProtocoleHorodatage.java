package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.DemandeHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MotifRefus;
import java.math.BigInteger;
import java.time.Instant;

/** Codage RFC 3161 et signature du jeton par la clé de la TSA. */
public interface ProtocoleHorodatage {

    /** @throws DemandeIllisible si le corps n'est pas une TimeStampReq DER */
    DemandeHorodatage lire(byte[] corps);

    /** @throws JetonImpossible si le module ne signe pas (HSM indisponible, session perdue) */
    byte[] emettre(DemandeHorodatage demande, BigInteger numeroSerie, Instant instant);

    byte[] refuser(MotifRefus motif);

    final class JetonImpossible extends RuntimeException {
        public JetonImpossible(Throwable cause) {
            super("Émission du jeton impossible.", cause);
        }
    }

    final class DemandeIllisible extends RuntimeException {
        public DemandeIllisible(Throwable cause) {
            super("Demande d'horodatage illisible.", cause);
        }
    }
}
