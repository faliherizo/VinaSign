package ca.vinaitsolution.vinasign.confiance.domain;

import java.net.URI;
import java.util.Objects;
import java.util.OptionalLong;

/**
 * Fichier téléchargeable d'une ancre publiée (VS-175) : adresse absolue du service de confiance et taille en octets,
 * quand le service l'annonce.
 */
public record FichierPublie(URI adresse, OptionalLong taille) {

    public FichierPublie {
        Objects.requireNonNull(adresse, "adresse");
        Objects.requireNonNull(taille, "taille");
        if (!adresse.isAbsolute() || !("http".equals(adresse.getScheme()) || "https".equals(adresse.getScheme()))) {
            throw new IllegalArgumentException("Adresse de téléchargement http(s) absolue attendue.");
        }
    }
}
