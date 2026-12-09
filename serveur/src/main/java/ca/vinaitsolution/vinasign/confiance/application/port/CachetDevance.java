package ca.vinaitsolution.vinasign.confiance.application.port;

/** Un autre passage (seconde réplique) a déjà fait avancer ce cachet : l'étape n'est pas rejouée. */
public class CachetDevance extends RuntimeException {

    public CachetDevance() {
        super("Cachet déjà avancé par un autre passage.");
    }
}
