package ca.vinaitsolution.vinasign.confiance.application.port;

/**
 * Module cryptographique de la plateforme qui détient, le temps d'une signature, la clé d'un certificat individuel
 * éphémère (VS-173, VS-ADR-012). La clé privée ne sort jamais du module.
 */
public interface ModuleCertificatsIndividuels {

    /** Génère une clé non extractible sous cette étiquette et rend la demande PKCS#10 (DER) de ce sujet, signée par elle. */
    byte[] demander(String etiquette, String sujet);

    /** Associe à la clé le certificat délivré (DER) ; refusé s'il ne porte pas la clé de l'étiquette. */
    void installer(String etiquette, byte[] certificat);

    /** Signature ECDSA SHA-256 (DER) des données par la clé de l'étiquette. */
    byte[] signer(String etiquette, byte[] donnees);

    /** Détruit la clé et son certificat ; sans effet si l'étiquette est absente. */
    void detruire(String etiquette);
}
