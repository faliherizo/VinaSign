package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.util.Optional;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;

/** CRL publiées par AC, en ajout seulement : un numéro déjà pris l'a été par une autre instance du service. */
public interface ArchiveCrl {

    Optional<CrlPubliee> derniere(String autorite);

    /** @throws NumeroCrlPris si une autre instance a publié ce numéro pour l'AC */
    void enregistrer(String autorite, CrlPubliee crl, byte[] der);

    /** CRL la plus récente, encodée en DER. */
    Optional<byte[]> courante(String autorite);

    final class NumeroCrlPris extends IllegalStateException {
        public NumeroCrlPris(String autorite, long numero, Throwable cause) {
            super("CRL n° " + numero + " déjà publiée pour l'AC « " + autorite + " ».", cause);
        }
    }
}
