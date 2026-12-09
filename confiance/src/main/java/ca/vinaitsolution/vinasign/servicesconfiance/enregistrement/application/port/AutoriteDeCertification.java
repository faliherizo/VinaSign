package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetDemande;

/** Émission par une AC de ce service (contexte autorite, VS-170) : signée, inscrite au registre, consignée. */
public interface AutoriteDeCertification {

    CertificatEmis emettre(ObjetDemande objet);
}
