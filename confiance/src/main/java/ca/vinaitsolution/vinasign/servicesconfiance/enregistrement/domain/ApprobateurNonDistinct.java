package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

/** Séparation des rôles : celui qui a déposé la demande ne la décide pas. */
public final class ApprobateurNonDistinct extends EnregistrementRefuse {

    public ApprobateurNonDistinct() {
        super("L'approbateur doit différer du demandeur.");
    }
}
