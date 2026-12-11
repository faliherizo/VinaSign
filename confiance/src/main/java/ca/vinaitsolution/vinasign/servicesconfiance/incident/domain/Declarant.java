package ca.vinaitsolution.vinasign.servicesconfiance.incident.domain;

import java.util.regex.Pattern;

/**
 * Personne qui ouvre un incident, désignée par l'identifiant opaque que la plateforme transmet après l'avoir
 * authentifiée (second facteur) : jamais un nom ni un courriel.
 */
public record Declarant(String identifiant) {

    private static final Pattern FORME = Pattern.compile("[a-z0-9][a-z0-9.-]{0,79}");

    public Declarant {
        if (identifiant == null || !FORME.matcher(identifiant).matches()) {
            throw new IllegalArgumentException("Identifiant du déclarant invalide.");
        }
    }

    /** Référence au journal des opérations. */
    public String reference() {
        return "personnel:" + identifiant;
    }
}
