package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.domain.AncreDeConfiance;

/** Lit un certificat soumis (PEM ou DER) comme ancre candidate. */
public interface LecteurAncre {

    /** @throws ca.vinaitsolution.vinasign.confiance.domain.ModificationRefusee.CertificatNonAncre s'il est illisible ou n'est pas celui d'une AC */
    AncreDeConfiance lire(byte[] certificat);
}
