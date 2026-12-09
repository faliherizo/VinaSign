package ca.vinaitsolution.vinasign.confiance.domain;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;

/**
 * Nom distinctif (RFC 4514) du cachet d'une organisation : son nom vérifié à l'inscription, en CN et en O, et son
 * identifiant VinaSign en SERIALNUMBER, qui distingue deux organisations de même nom. Le nom est échappé : une virgule
 * ou un signe égal dans le nom d'une organisation ne peut pas ajouter d'attribut au sujet. Un nom plus long que la borne
 * X.520 de CN et de O (64 caractères) y est tronqué : l'inscription accepte 200 caractères, et la demande du cachet ne
 * doit pas faire échouer la validation de l'organisation ; le SERIALNUMBER reste l'identification exacte.
 */
public final class SujetCachet {

    private static final int LONGUEUR_MAX = 64;

    private SujetCachet() {
    }

    public static String de(String nom, IdentifiantOrganisation organisation) {
        String n = nom == null ? "" : nom.strip();
        if (n.isEmpty()) {
            throw new IllegalArgumentException("Nom d'organisation absent.");
        }
        String e = echapper(tronquer(n));
        return "CN=" + e + ",O=" + e + ",SERIALNUMBER=" + organisation.valeur();
    }

    /**
     * Au plus 64 unités UTF-16 (la borne que vérifient les bibliothèques X.509), sans couper un caractère hors du plan de
     * base en deux ni laisser d'espace final.
     */
    static String tronquer(String nom) {
        if (nom.length() <= LONGUEUR_MAX) {
            return nom;
        }
        int fin = Character.isHighSurrogate(nom.charAt(LONGUEUR_MAX - 1)) ? LONGUEUR_MAX - 1 : LONGUEUR_MAX;
        return nom.substring(0, fin).strip();
    }

    /** Échappement RFC 4514 § 2.4 ; le nom est déjà débarrassé de ses espaces de tête et de fin. */
    static String echapper(String valeur) {
        StringBuilder b = new StringBuilder(valeur.length() + 8);
        for (int i = 0; i < valeur.length(); i++) {
            char c = valeur.charAt(i);
            if ("\\,+\"<>;=".indexOf(c) >= 0 || (i == 0 && c == '#')) {
                b.append('\\');
            }
            b.append(c);
        }
        return b.toString();
    }
}
