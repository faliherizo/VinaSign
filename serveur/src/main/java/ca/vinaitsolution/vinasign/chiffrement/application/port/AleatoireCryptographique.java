package ca.vinaitsolution.vinasign.chiffrement.application.port;

/** Octets aléatoires de qualité cryptographique : clés de données et nonces (VS-133). */
@FunctionalInterface
public interface AleatoireCryptographique {

    byte[] octets(int nombre);
}
