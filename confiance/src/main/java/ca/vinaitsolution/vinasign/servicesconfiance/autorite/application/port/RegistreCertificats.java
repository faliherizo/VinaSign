package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;

/** Inscription des certificats émis : source du statut OCSP et des CRL. Un numéro déjà inscrit pour l'AC est refusé. */
public interface RegistreCertificats {

    void inscrire(String autorite, Emission emission);

    final class NumeroDejaInscrit extends IllegalStateException {
        public NumeroDejaInscrit(String autorite, Throwable cause) {
            super("Numéro de série déjà inscrit pour l'AC « " + autorite + " ».", cause);
        }
    }
}
