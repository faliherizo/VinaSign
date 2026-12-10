package ca.vinaitsolution.vinasign.enveloppe.domain;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;

/** Deux révisions simultanées visaient la même version : la seconde est refusée plutôt que d'écraser la première. */
public class ModeleModifie extends ErreurMetier {

    public ModeleModifie() {
        super(Nature.CONFLIT, "modele-modifie", "Le modèle vient d'être révisé par ailleurs ; relire la dernière version avant de le réviser.");
    }
}
