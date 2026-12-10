package ca.vinaitsolution.vinasign.commun.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentiteSignataire;

/**
 * Signature PAdES personnelle d'un signataire présent, en révision incrémentale du PDF (VS-130, VS-ADR-013).
 * {@code SignaturePersonnelleRefusee} si son identité n'est pas vérifiée assez récemment, ou si le certificat ne peut
 * être émis.
 */
public interface SignaturePersonnelle {

    /** @param nom nom du signataire, porté par son certificat */
    byte[] signer(IdentiteSignataire signataire, String nom, byte[] pdf);
}
