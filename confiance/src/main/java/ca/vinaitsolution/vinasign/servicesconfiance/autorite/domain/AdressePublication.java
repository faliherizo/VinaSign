package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Adresse de publication portée par un certificat (CRL, OCSP, certificat de l'émettrice). Elle est figée dans des
 * certificats valides des années : un hôte de poste, une adresse IP ou un schéma autre que HTTP la rendraient
 * injoignable ou non conforme (RFC 5280 § 4.2.1.13 : les vérificateurs suivent HTTP ou LDAP, HTTPS crée une boucle).
 */
public record AdressePublication(URI uri) {

    private static final Pattern FQDN = Pattern.compile("([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}");

    public AdressePublication {
        Objects.requireNonNull(uri, "adresse");
        String hote = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!"http".equals(uri.getScheme()) || !FQDN.matcher(hote).matches() || hote.endsWith(".localhost")
                || uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException("Adresse de publication : http:// suivi d'un nom de domaine qualifié, sans requête.");
        }
    }

    public static AdressePublication de(String adresse) {
        return new AdressePublication(URI.create(adresse));
    }

    @Override
    public String toString() {
        return uri.toString();
    }
}
