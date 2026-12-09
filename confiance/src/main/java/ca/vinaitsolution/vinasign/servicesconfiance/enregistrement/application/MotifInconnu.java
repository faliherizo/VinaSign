package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.EnregistrementRefuse;

/** Le motif n'est pas (ou plus) actif au référentiel. */
public final class MotifInconnu extends EnregistrementRefuse {

    public MotifInconnu() {
        super("Motif de refus absent du référentiel ou inactif.");
    }
}
