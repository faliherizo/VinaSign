package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.math.BigInteger;
import java.util.regex.Pattern;

/**
 * Numéro de série saisi tel qu'il figure au certificat (« 4F:2A:91 », « 4f2a91 ») : hexadécimal, majuscules et
 * séparateurs « : » admis, entier strictement positif d'au plus 20 octets (RFC 5280 § 4.1.2.2). Le registre le garde
 * en hexadécimal minuscule sans zéro de tête ; la valeur entière est la même.
 */
public final class NumeroSerie {

    private static final Pattern FORME = Pattern.compile("[0-9a-fA-F]+(:[0-9a-fA-F]+)*");
    private static final int OCTETS_MAXIMAUX = 20;

    private NumeroSerie() {
    }

    /** @throws IllegalArgumentException si le texte n'est pas un numéro de série admissible (non recopié) */
    public static BigInteger lire(String texte) {
        if (texte == null || texte.length() > 3 * OCTETS_MAXIMAUX + 2 || !FORME.matcher(texte).matches()) {
            throw new IllegalArgumentException("Numéro de série : hexadécimal attendu, « : » admis entre les octets.");
        }
        BigInteger numero = new BigInteger(texte.replace(":", ""), 16);
        if (numero.signum() == 0 || numero.bitLength() > 8 * OCTETS_MAXIMAUX) {
            throw new IllegalArgumentException("Numéro de série : entier positif d'au plus 20 octets.");
        }
        return numero;
    }
}
