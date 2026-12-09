package ca.vinaitsolution.vinasign.confiance.application.port;

/**
 * Signature par la clé d'un cachet d'organisation, dans le module (VS-171). Séparé de {@link ModuleCachets} : le suivi
 * génère et installe, la signature ne fait que signer.
 */
public interface SignatureCachets {

    /** Signature ECDSA (DER) de cette empreinte SHA-256 par la clé de cette étiquette ; refusée si la clé est absente. */
    byte[] signerEmpreinte(String etiquette, byte[] sha256);
}
