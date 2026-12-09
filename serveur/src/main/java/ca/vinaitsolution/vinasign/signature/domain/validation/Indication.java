package ca.vinaitsolution.vinasign.signature.domain.validation;

/**
 * Indication principale d'ETSI EN 319 102-1 § 5.1.3. Valeur normative portée par la décision de {@link ProcessusValidation} ;
 * son libellé affiché vient du référentiel {@code indication-validation}.
 */
public enum Indication {
    TOTAL_PASSED("total-passed"),
    TOTAL_FAILED("total-failed"),
    INDETERMINATE("indeterminate");

    private final String code;

    Indication(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
