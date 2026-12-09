package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Attributs techniques d'une opération (empreinte, motif, profil…), triés par clé : leur forme canonique est stable. Clés
 * et valeurs sont contraintes (pas d'arobase, pas de séparateur de la forme canonique, longueur bornée) : ni courriel ni
 * texte libre, donc aucune donnée personnelle par mégarde.
 */
public record Details(SortedMap<String, String> attributs) {

    private static final Pattern CLE = Pattern.compile("[a-z][a-zA-Z0-9]{0,39}");
    private static final Pattern VALEUR = Pattern.compile("[^@|;=\\n\\r]{0,200}");
    public static final Details AUCUN = new Details(Map.of());

    public Details(Map<String, String> attributs) {
        this(new TreeMap<>(Objects.requireNonNull(attributs, "détails")));
    }

    public Details {
        attributs.forEach((cle, valeur) -> {
            if (!CLE.matcher(cle).matches() || valeur == null || !VALEUR.matcher(valeur).matches()) {
                throw new IllegalArgumentException("Détail de journal invalide pour la clé de " + cle.length() + " caractères.");
            }
        });
        attributs = Collections.unmodifiableSortedMap(new TreeMap<>(attributs));
    }

    /** Forme canonique : {@code cle=valeur} triés, séparés par des points-virgules. */
    public String canonique() {
        return attributs.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining(";"));
    }

    /** Relit la forme canonique : clés et valeurs ne contiennent ni « ; » ni « = », la lecture est sans ambiguïté. */
    public static Details depuisCanonique(String canonique) {
        if (canonique.isEmpty()) {
            return AUCUN;
        }
        Map<String, String> attributs = new TreeMap<>();
        for (String paire : canonique.split(";", -1)) {
            String[] cleValeur = paire.split("=", 2);
            if (cleValeur.length != 2) {
                throw new IllegalArgumentException("Forme canonique des détails invalide.");
            }
            attributs.put(cleValeur[0], cleValeur[1]);
        }
        return new Details(attributs);
    }

    public String valeur(String cle) {
        return attributs.get(cle);
    }
}
