package ca.vinaitsolution.vinasign.servicesconfiance.controle.application;

/** Aucune opération sensible de cet identifiant. */
public class OperationIntrouvable extends RuntimeException {

    public OperationIntrouvable() {
        super("Opération sensible introuvable.");
    }
}
