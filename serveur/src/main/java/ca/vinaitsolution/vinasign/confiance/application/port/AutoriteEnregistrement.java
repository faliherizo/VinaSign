package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.domain.CertificatCachet;
import java.util.UUID;

/** Autorité d'enregistrement des services de confiance Vina (VS-172), sur le connecteur interne. */
public interface AutoriteEnregistrement {

    /** @param demandeur référence opaque de qui demande ; l'approbateur devra en différer */
    UUID deposer(String sujet, byte[] demandePkcs10, String demandeur);

    Avis consulter(UUID demande);

    /** Où en est une demande déposée. */
    sealed interface Avis {
    }

    record EnAttente() implements Avis {
    }

    record Approuvee(CertificatCachet certificat) implements Avis {
    }

    /** @param motif code du motif de refus (référentiel de l'autorité d'enregistrement) */
    record Refusee(String motif) implements Avis {
    }
}
