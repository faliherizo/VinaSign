package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.net.URI;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Adresses publiques des AC Vina (VS-175), toutes dérivées d'une seule base : le certificat d'une AC sous
 * {@code /ac/<code>.cer}, sa CRL sous {@code /crl/<code>.crl}. Les extensions AIA et CDP d'un certificat émis désignent
 * donc exactement ce que le service publie ; aucune adresse n'est saisie AC par AC.
 */
public record PointsDePublication(AdressePublication base) {

    private static final Pattern CODE = Pattern.compile("[a-z0-9]([a-z0-9-]{0,58}[a-z0-9])?");

    public PointsDePublication {
        Objects.requireNonNull(base, "adresse de base");
        // Une adresse http:// est hiérarchique : son chemin brut vaut au moins la chaîne vide, jamais null.
        if (base.uri().getRawPath().endsWith("/")) {
            base = AdressePublication.de(base.toString().substring(0, base.toString().length() - 1));
        }
    }

    public AdressePublication certificat(String code) {
        return sous("/ac/", code, ".cer");
    }

    public AdressePublication crl(String code) {
        return sous("/crl/", code, ".crl");
    }

    private AdressePublication sous(String dossier, String code, String extension) {
        return new AdressePublication(URI.create(base + dossier + exigerCode(code) + extension));
    }

    /** Code d'AC ou de document publié : minuscules, chiffres et tirets, comme une partie de chemin sans encodage. */
    public static String exigerCode(String code) {
        if (code == null || !CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("Code publié : minuscules, chiffres et tirets (60 au plus).");
        }
        return code;
    }
}
