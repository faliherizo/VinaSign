package ca.vinaitsolution.vinasign.servicesconfiance.controle.domain;

import java.util.regex.Pattern;

/**
 * Personne qui propose ou décide une opération sensible, désignée par un identifiant opaque transmis par la plateforme
 * qui l'a authentifiée (authentification forte) : jamais un nom ni un courriel.
 */
public record Decideur(String identifiant) {

    private static final Pattern FORME = Pattern.compile("[a-z0-9][a-z0-9.-]{0,79}");

    public Decideur {
        if (identifiant == null || !FORME.matcher(identifiant).matches()) {
            throw new IllegalArgumentException("Identifiant de décideur invalide.");
        }
    }

    /** Référence au journal des opérations. */
    public String reference() {
        return "personnel:" + identifiant;
    }
}
