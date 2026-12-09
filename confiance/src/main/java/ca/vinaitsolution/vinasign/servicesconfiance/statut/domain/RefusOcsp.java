package ca.vinaitsolution.vinasign.servicesconfiance.statut.domain;

/** Réponses OCSP sans statut (RFC 6960 § 2.3) : invariants du protocole, non liste métier. */
public enum RefusOcsp {
    DEMANDE_MALFORMEE,
    NON_AUTORISEE,
    ERREUR_INTERNE
}
