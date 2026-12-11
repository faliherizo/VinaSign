package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

/**
 * Statut d'un certificat déduit du registre ({@link FicheCertificat#statut}) : invariant du domaine, son code est celui
 * du référentiel {@code etat-service-confiance}, qui en porte les libellés.
 */
public enum StatutRegistre {
    VALIDE("valide"),
    REVOQUE("revoque"),
    SUSPENDU("suspendu"),
    EXPIRE("expire");

    private final String code;

    StatutRegistre(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
