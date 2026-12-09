package ca.vinaitsolution.vinasign.commun.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;

/**
 * Fournisseur de confiance effectif d'une organisation (VS-157) : la signature en lit l'adaptateur, sans connaître le
 * référentiel ni le choix de l'organisation.
 */
public interface FournisseursDeConfiance {

    /** Code de l'adaptateur qui signe et horodate pour cette organisation, dans la juridiction de la plateforme. */
    String adaptateur(IdentifiantOrganisation organisation);
}
