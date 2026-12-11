package ca.vinaitsolution.vinasign.servicesconfiance.controle.domain;

/** Étape d'une opération sensible : invariant de la machine d'états, son code est celui de la base. */
public enum EtatOperation {

    PROPOSEE("proposee"),
    APPROUVEE("approuvee"),
    REJETEE("rejetee");

    private final String code;

    EtatOperation(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    /** @throws IllegalArgumentException si le code n'est celui d'aucun état (non recopié : il vient de l'appelant) */
    public static EtatOperation depuisCode(String code) {
        for (EtatOperation etat : values()) {
            if (etat.code.equals(code)) {
                return etat;
            }
        }
        throw new IllegalArgumentException("État d'opération inconnu.");
    }
}
