package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

/** Révocation, suspension ou levée impossible depuis le statut actuel du certificat. */
public class RevocationRefusee extends RuntimeException {

    public RevocationRefusee(String message) {
        super(message);
    }
}
