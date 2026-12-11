package ca.vinaitsolution.vinasign.servicesconfiance.referentiel.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Valeur active d'un référentiel du service (état affiché, motif de révocation, type d'opération) : son code, son
 * libellé dans chaque langue servie et ses attributs (code CRL, exigence d'une date, tonalité…). Une valeur ajoutée en
 * base paraît sans redéploiement ; aucune ne s'écrit dans le code.
 *
 * @param attributs chaînes, booléens ou nombres seulement : rien d'autre ne traverse la frontière JSON
 */
public record ValeurReferentiel(String code, Libelles libelles, Map<String, Object> attributs) {

    public ValeurReferentiel {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(libelles, "libellés");
        Objects.requireNonNull(attributs, "attributs");
        attributs.forEach(ValeurReferentiel::exigerScalaire);
        attributs = Collections.unmodifiableMap(new LinkedHashMap<>(attributs));
    }

    private static void exigerScalaire(String cle, Object valeur) {
        if (!(valeur instanceof String || valeur instanceof Boolean || valeur instanceof Number)) {
            throw new IllegalArgumentException("Attribut « " + cle + " » : chaîne, booléen ou nombre attendu.");
        }
    }

    /** Libellés dans les deux langues servies : aucun ne manque. */
    public record Libelles(String fr, String en) {
        public Libelles {
            Objects.requireNonNull(fr, "libellé français");
            Objects.requireNonNull(en, "libellé anglais");
        }
    }
}
