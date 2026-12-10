package ca.vinaitsolution.vinasign.commun.application.port;

/**
 * Chiffrement des objets stockés sous la clé de données de l'organisation courante (VS-133, VS-ADR-014). La clé de
 * l'objet est liée au chiffré : un objet déplacé sous une autre clé ne se déchiffre pas.
 */
public interface ChiffrementObjets {

    /** Chiffré si l'organisation courante a une clé de données ; le clair tel quel sinon. */
    byte[] chiffrer(String cle, byte[] clair);

    /** Clair d'un objet chiffré ; un objet écrit en clair est rendu tel quel. {@code CleOrganisationRevoquee} si la clé est révoquée. */
    byte[] dechiffrer(String cle, byte[] contenu);
}
