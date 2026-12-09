package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

/** Bits de l'extension keyUsage (RFC 5280 § 4.2.1.3) : invariants de la norme, non liste métier. */
public enum UsageCle {
    SIGNATURE_NUMERIQUE,
    NON_REPUDIATION,
    CHIFFREMENT_CLE,
    CHIFFREMENT_DONNEES,
    ACCORD_CLE,
    SIGNATURE_CERTIFICAT,
    SIGNATURE_CRL
}
