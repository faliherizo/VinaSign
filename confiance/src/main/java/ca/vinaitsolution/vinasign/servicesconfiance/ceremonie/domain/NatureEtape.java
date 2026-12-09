package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

/**
 * Ce que l'outil fait à une étape : invariants de l'outil, non liste métier. Une étape manuelle (génération de clé par
 * l'outil du HSM, remise d'une carte, mise sous scellé) est seulement constatée et attestée.
 */
public enum NatureEtape {
    MANUELLE,
    RACINE_AUTO_SIGNEE,
    AC_SUBORDONNEE_SIGNEE,
    CRL_RACINE_SIGNEE
}
