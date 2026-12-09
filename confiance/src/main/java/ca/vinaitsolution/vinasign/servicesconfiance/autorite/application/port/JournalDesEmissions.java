package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;

/** Trace inaltérable de chaque émission (journal des opérations, VS-155), sans le sujet qui peut nommer une personne. */
public interface JournalDesEmissions {

    void emis(String autorite, Emission emission);
}
