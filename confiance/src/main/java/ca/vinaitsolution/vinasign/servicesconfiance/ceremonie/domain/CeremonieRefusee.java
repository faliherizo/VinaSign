package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

/** Règle de la cérémonie enfreinte : la cérémonie s'arrête, rien n'est consigné pour l'étape fautive. */
public final class CeremonieRefusee extends RuntimeException {

    public CeremonieRefusee(String message) {
        super(message);
    }
}
