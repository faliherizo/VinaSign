package ca.vinaitsolution.vinasign.confiance.domain;

import java.util.Arrays;

/**
 * Étape du cachet d'une organisation (VS-171) : invariant de la machine d'états de {@link CachetOrganisation}. Le code
 * est celui de la base ; un libellé affiché viendra du référentiel {@code etat-cachet-organisation}.
 */
public enum EtatCachet {

    /** Demandé à la vérification de l'organisation ou au renouvellement ; la clé n'est pas encore générée. */
    A_DEPOSER("a-deposer"),
    /** Clé générée dans le module, demande déposée à l'autorité d'enregistrement : en attente d'un opérateur. */
    DEPOSE("depose"),
    /** Certificat émis par l'AC Vina et installé auprès de la clé. */
    EMIS("emis"),
    /** Refusé par l'opérateur d'enregistrement, avec son motif. */
    REFUSE("refuse"),
    /** Remplacé par le cachet de son renouvellement. */
    REMPLACE("remplace");

    private final String code;

    EtatCachet(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static EtatCachet deCode(String code) {
        return Arrays.stream(values()).filter(e -> e.code.equals(code)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("État de cachet inconnu : " + code + "."));
    }
}
