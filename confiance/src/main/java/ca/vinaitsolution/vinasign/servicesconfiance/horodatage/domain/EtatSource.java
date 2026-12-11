package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

/**
 * Sort d'une source de temps dans la sélection de chrony (VS-161) : invariant du domaine, son code est celui du
 * référentiel {@code etat-service-confiance}, qui en porte les libellés.
 */
public enum EtatSource {
    /** Choisie ou combinée pour régler l'horloge. */
    RETENUE("retenue"),
    /** Joignable et saine, mais non combinée. */
    CANDIDATE("candidate"),
    /** Aucune réponse récente. */
    INJOIGNABLE("injoignable"),
    /** Jugée fausse ou trop variable, mise en minorité. */
    ECARTEE("ecartee");

    private final String code;

    EtatSource(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
