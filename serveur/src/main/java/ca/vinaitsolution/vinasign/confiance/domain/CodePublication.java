package ca.vinaitsolution.vinasign.confiance.domain;

import java.util.regex.Pattern;

/**
 * Code d'une AC ou d'un document publié par les services de confiance (VS-175) : minuscules, chiffres et tirets, comme
 * une partie de chemin sans encodage. Un code venu du service distant est vérifié avant de servir à composer une adresse
 * de téléchargement : il ne peut ni changer de dossier, ni porter de requête.
 */
public record CodePublication(String valeur) {

    private static final Pattern FORMAT = Pattern.compile("[a-z0-9]([a-z0-9-]{0,58}[a-z0-9])?");

    public CodePublication {
        if (valeur == null || !FORMAT.matcher(valeur).matches()) {
            throw new IllegalArgumentException("Code publié : minuscules, chiffres et tirets (60 au plus).");
        }
    }

    @Override
    public String toString() {
        return valeur;
    }
}
