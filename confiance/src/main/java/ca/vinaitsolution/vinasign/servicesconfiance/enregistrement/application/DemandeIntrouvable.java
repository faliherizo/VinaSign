package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application;

/** Aucune demande sous cet identifiant. */
public final class DemandeIntrouvable extends RuntimeException {

    public DemandeIntrouvable() {
        super("Demande introuvable.");
    }
}
