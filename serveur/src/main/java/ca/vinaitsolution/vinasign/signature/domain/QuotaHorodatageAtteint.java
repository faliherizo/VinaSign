package ca.vinaitsolution.vinasign.signature.domain;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;

/** Quota mensuel d'horodatages du plan atteint (VS-165). */
public class QuotaHorodatageAtteint extends ErreurMetier {

    public QuotaHorodatageAtteint() {
        super(Nature.INTERDIT, "quota-horodatages-atteint", "Le quota mensuel d'horodatages du plan est atteint.");
    }
}
