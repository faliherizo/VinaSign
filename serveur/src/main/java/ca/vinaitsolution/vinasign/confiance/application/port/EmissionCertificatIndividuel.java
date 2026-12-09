package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.domain.AttestationIdentite;

/** Émission d'un certificat individuel éphémère par l'AC Vina, sur identité vérifiée (VS-173), connecteur interne. */
public interface EmissionCertificatIndividuel {

    /** @return le certificat délivré (DER) */
    byte[] emettre(String sujet, byte[] demandePkcs10, AttestationIdentite attestation);
}
