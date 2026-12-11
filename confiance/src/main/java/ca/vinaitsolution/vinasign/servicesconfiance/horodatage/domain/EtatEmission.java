package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

/**
 * Ce que la TSA ferait d'une demande à cet instant, du seul point de vue de l'horloge (VS-161) : invariant du domaine,
 * son code est celui du référentiel {@code etat-service-confiance}.
 */
public enum EtatEmission {
    /** La politique accepte l'horloge. */
    EMET("emet"),
    /** Un relevé existe, mais l'horloge est hors tolérance ou son écart n'est plus établi. */
    REFUSE("refuse"),
    /** Aucun relevé : on ne sait rien de l'horloge, et la politique ne tolère pas de l'ignorer. */
    INCONNU("inconnu");

    private final String code;

    EtatEmission(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static EtatEmission de(PolitiqueHorodatage politique, MesureHorloge mesure, boolean releveConnu) {
        if (politique.horlogeFiable(mesure)) {
            return EMET;
        }
        return releveConnu ? REFUSE : INCONNU;
    }
}
