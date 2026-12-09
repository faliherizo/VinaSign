package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;

/** Conserve chaque relevé de synchronisation : preuve, pour l'audit, de l'exactitude déclarée dans les jetons. */
public interface ConservationReleves {
    void conserver(ReleveSynchronisation releve);
}
