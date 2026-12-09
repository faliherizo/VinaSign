package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

/**
 * Motifs de refus d'un jeton, fixés par RFC 3161 (§ 2.4.2, PKIFailureInfo) : invariants du protocole, non liste métier.
 */
public enum MotifRefus {
    ALGORITHME_REFUSE,
    DEMANDE_MALFORMEE,
    POLITIQUE_NON_ACCEPTEE,
    EXTENSION_NON_ACCEPTEE,
    TEMPS_INDISPONIBLE,
    ECHEC_SYSTEME
}
