package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

/** L'attestation d'identité ne permet pas l'émission : niveau d'assurance non accepté, ou vérification trop ancienne. */
public final class AttestationIrrecevable extends EnregistrementRefuse {

    public AttestationIrrecevable(String message) {
        super(message);
    }
}
