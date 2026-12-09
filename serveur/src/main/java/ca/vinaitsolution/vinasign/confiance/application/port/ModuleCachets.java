package ca.vinaitsolution.vinasign.confiance.application.port;

/** Module cryptographique de la plateforme qui détient les clés des cachets d'organisation (VS-171, VS-ADR-010). */
public interface ModuleCachets {

    /**
     * Génère dans le module une clé non extractible sous cette étiquette, et rend la demande PKCS#10 (DER) de ce sujet,
     * signée par cette clé : la clé privée ne sort jamais du module.
     */
    byte[] demander(String etiquette, String sujet);

    /** Associe à la clé de cette étiquette le certificat délivré (DER), qui remplace le certificat provisoire. */
    void installer(String etiquette, byte[] certificat);
}
