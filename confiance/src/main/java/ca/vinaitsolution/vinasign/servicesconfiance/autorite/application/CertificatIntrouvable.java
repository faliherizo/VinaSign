package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

/** Aucun certificat de ce numéro au registre d'aucune AC. */
public class CertificatIntrouvable extends RuntimeException {

    public CertificatIntrouvable() {
        super("Aucun certificat de ce numéro de série au registre.");
    }
}
