package ca.vinaitsolution.vinasign.enveloppe.domain;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;

/** Modèle absent, ou d'une autre organisation : la réponse ne révèle pas lequel. */
public class ModeleIntrouvable extends ErreurMetier {

    public ModeleIntrouvable() {
        super(Nature.INTROUVABLE, "modele-introuvable", "Modèle d'enveloppe introuvable.");
    }
}
