package ca.vinaitsolution.vinasign.signature.domain.validation;

/**
 * Sous-indications d'ETSI EN 319 102-1 § 5.1.3 que le processus sait établir. Libellés au référentiel
 * {@code sous-indication-validation}.
 */
public enum SousIndication {
    FORMAT_FAILURE("format-failure", Indication.TOTAL_FAILED),
    HASH_FAILURE("hash-failure", Indication.TOTAL_FAILED),
    SIG_CRYPTO_FAILURE("sig-crypto-failure", Indication.TOTAL_FAILED),
    NO_CERTIFICATE_CHAIN_FOUND("no-certificate-chain-found", Indication.INDETERMINATE),
    REVOKED_NO_POE("revoked-no-poe", Indication.INDETERMINATE),
    OUT_OF_BOUNDS_NO_POE("out-of-bounds-no-poe", Indication.INDETERMINATE),
    NOT_YET_VALID("not-yet-valid", Indication.INDETERMINATE),
    TRY_LATER("try-later", Indication.INDETERMINATE);

    private final String code;
    private final Indication indication;

    SousIndication(String code, Indication indication) {
        this.code = code;
        this.indication = indication;
    }

    public String code() {
        return code;
    }

    /** Une sous-indication n'accompagne qu'une seule indication (EN 319 102-1, tableau 5). */
    public Indication indication() {
        return indication;
    }
}
