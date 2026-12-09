package ca.vinaitsolution.vinasign.signature.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;

/** Cachet qui signe pour une organisation : celui de l'adaptateur de son fournisseur de confiance (VS-157). */
public interface CachetsDesOrganisations {

    Cachet de(IdentifiantOrganisation organisation);
}
