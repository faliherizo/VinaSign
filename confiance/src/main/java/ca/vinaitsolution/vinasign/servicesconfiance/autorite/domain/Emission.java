package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Certificat à émettre, décidé par le domaine : profil, sujet, numéro de série, validité. Le numéro de série est
 * positif et tient en 20 octets (RFC 5280 § 4.1.2.2).
 */
public record Emission(ProfilCertificat profil, String sujet, BigInteger numero, Instant debut, Instant fin) {

    private static final Pattern NOM = Pattern.compile("(?i)([a-z]+|[0-9.]+)=[^,]+(,\\s*([a-z]+|[0-9.]+)=[^,]+)*");

    public Emission {
        Objects.requireNonNull(profil, "profil");
        Objects.requireNonNull(sujet, "sujet");
        Objects.requireNonNull(numero, "numéro de série");
        Objects.requireNonNull(debut, "début");
        Objects.requireNonNull(fin, "fin");
        if (!NOM.matcher(sujet).matches() || !sujet.toUpperCase().contains("CN=")) {
            throw new IllegalArgumentException("Sujet : nom distinctif avec un nom commun (CN=…).");
        }
        if (numero.signum() <= 0 || numero.bitLength() > 159) {
            throw new IllegalArgumentException("Numéro de série : entier positif d'au plus 20 octets.");
        }
        if (!fin.isAfter(debut)) {
            throw new IllegalArgumentException("Validité : la fin suit le début.");
        }
    }

    /** Référence de journal du certificat : jamais le sujet, qui peut nommer une personne. */
    public String reference() {
        return "certificat:" + numero.toString(16);
    }
}
