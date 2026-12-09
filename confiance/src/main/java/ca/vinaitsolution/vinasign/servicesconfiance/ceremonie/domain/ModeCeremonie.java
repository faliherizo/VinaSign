package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

/** Répétition à blanc (SoftHSM2, sans valeur) ou production (HSM de Vina) : la seconde exige la première (VS-154). */
public enum ModeCeremonie {
    REPETITION,
    PRODUCTION
}
