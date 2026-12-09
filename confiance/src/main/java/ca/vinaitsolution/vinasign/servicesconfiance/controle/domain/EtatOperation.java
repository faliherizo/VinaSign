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
}
