package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.infrastructure;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** SHA-256 des produits de la cérémonie. */
final class Empreintes {

    private Empreintes() {
    }

    static byte[] sha256(byte[] donnees) {
        return condenseur("SHA-256").digest(donnees);
    }

    static MessageDigest condenseur(String algorithme) {
        try {
            return MessageDigest.getInstance(algorithme);
        } catch (NoSuchAlgorithmException absent) {
            throw new IllegalStateException("Condensé " + algorithme + " indisponible.", absent);
        }
    }
}
