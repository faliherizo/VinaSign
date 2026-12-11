package ca.vinaitsolution.vinasign.servicesconfiance.referentiel.application;

/** Aucun référentiel de ce type. Le type n'est pas recopié : il vient de l'appelant. */
public class ReferentielInconnu extends RuntimeException {

    public ReferentielInconnu() {
        super("Référentiel inconnu.");
    }
}
