package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import java.util.List;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatAc;

/** Certificats des AC Vina à publier : racine hors ligne comprise, jamais une clé. */
public interface CertificatsDesAc {

    List<CertificatAc> publies();
}
