package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

/** Rang du journal et empreinte de tête qu'un jeton VinaSign Time atteste (ancrage consigné ou annoncé par un export). */
public interface PointAncre {

    long rang();

    Empreinte tete();
}
