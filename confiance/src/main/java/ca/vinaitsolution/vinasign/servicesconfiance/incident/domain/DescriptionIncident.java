package ca.vinaitsolution.vinasign.servicesconfiance.incident.domain;

import java.util.regex.Pattern;

/**
 * Constat de la personne qui ouvre l'incident : texte borné, conservé avec l'incident mais jamais consigné au journal
 * chaîné ni journalisé. Les personnes y sont désignées par leur rôle ; une arobase (courriel) est refusée, et le refus
 * ne recopie jamais le texte.
 */
public record DescriptionIncident(String texte) {

    public static final int LONGUEUR_MAXIMALE = 500;
    private static final Pattern INTERDITS = Pattern.compile("[@\\p{Cntrl}&&[^\\n]]");

    public DescriptionIncident {
        texte = texte == null ? "" : texte.replace("\r\n", "\n").strip();
        if (texte.isEmpty() || texte.length() > LONGUEUR_MAXIMALE) {
            throw new DescriptionInvalide("Constat absent ou de plus de " + LONGUEUR_MAXIMALE + " caractères.");
        }
        if (INTERDITS.matcher(texte).find()) {
            throw new DescriptionInvalide("Constat refusé : ni courriel ni caractère de contrôle ; désigner les personnes par leur rôle.");
        }
    }

    /** Constat refusé ; le message ne cite jamais le texte, qui pourrait contenir la donnée refusée. */
    public static final class DescriptionInvalide extends IllegalArgumentException {
        DescriptionInvalide(String message) {
            super(message);
        }
    }
}
