package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

/**
 * Raison pour laquelle un jeton d'ancrage ou le sceau d'un export ne prouve rien. Codes du contrat de l'API interne
 * (la console en tire ses libellés), pas une liste métier.
 */
public enum MotifJeton {
    ILLISIBLE("jeton-illisible"),
    EMPREINTE_DIFFERENTE("empreinte-differente"),
    RANG_HORS_EXTRAIT("rang-hors-extrait"),
    SIGNATURE_INVALIDE("signature-invalide"),
    CERTIFICAT_HORS_HIERARCHIE("certificat-hors-hierarchie");

    private final String code;

    MotifJeton(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
