package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

/** Refus de l'autorité d'enregistrement : une règle de la politique de certification n'est pas tenue. */
public class EnregistrementRefuse extends RuntimeException {

    public EnregistrementRefuse(String message) {
        super(message);
    }
}
