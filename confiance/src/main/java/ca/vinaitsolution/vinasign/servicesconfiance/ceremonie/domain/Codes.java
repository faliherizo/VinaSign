package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

import java.util.regex.Pattern;

/** Codes et textes du procès-verbal : une ligne chacun, sans séparateur de la forme canonique. */
final class Codes {

    private static final Pattern CODE = Pattern.compile("[a-z0-9]([a-z0-9-]{0,58}[a-z0-9])?");
    private static final Pattern TEXTE = Pattern.compile("[^|\\n\\r]{1,200}");

    private Codes() {
    }

    static String code(String valeur, String nature) {
        if (valeur == null || !CODE.matcher(valeur).matches()) {
            throw new CeremonieRefusee(nature + " invalide : minuscules, chiffres et tirets.");
        }
        return valeur;
    }

    static String texte(String valeur, String nature) {
        if (valeur == null || valeur.isBlank() || !TEXTE.matcher(valeur).matches()) {
            throw new CeremonieRefusee(nature + " : une ligne de 1 à 200 caractères, sans « | ».");
        }
        return valeur.strip();
    }
}
