package ca.vinaitsolution.vinasign.commun.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;

/**
 * Scellement du document final d'une organisation (VS-157, VS-171) : par son cachet propre émis par l'AC Vina s'il l'est,
 * sinon par le fournisseur de confiance qu'elle a choisi, sinon par la plateforme. Le contexte qui scelle ne connaît
 * aucun de ces choix.
 */
public interface ScellementOrganisations {

    byte[] scellerPdf(IdentifiantOrganisation organisation, byte[] pdf, String motif);
}
