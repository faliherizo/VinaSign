package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.chrony;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ReleveurSynchronisation.ReleveImpossible;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lecture des sorties CSV de chronyc ({@code -c -n}). Les valeurs sont arrondies vers le haut à la nanoseconde : la
 * borne d'erreur n'est jamais sous-estimée. Une sortie inattendue rend le relevé impossible, jamais un écart nul.
 */
final class SortieChronyc {

    /** Champs de {@code tracking} : … 4 décalage système, … 10 délai racine, 11 dispersion racine, … 13 état. */
    private static final int CHAMPS_SUIVI = 14;
    private static final String NON_SYNCHRONISEE = "Not synchronised";
    private static final Set<String> RETENUES = Set.of("*", "+");

    record Suivi(boolean synchronisee, Duration decalage, Duration delaiRacine, Duration dispersionRacine) {
    }

    private SortieChronyc() {
    }

    static Suivi suivi(String tracking) {
        List<String[]> lignes = lignes(tracking);
        if (lignes.size() != 1 || lignes.get(0).length != CHAMPS_SUIVI) {
            throw new ReleveImpossible("Sortie de « chronyc tracking » inattendue.");
        }
        String[] c = lignes.get(0);
        return new Suivi(!NON_SYNCHRONISEE.equals(c[13]), secondes(c[4]), secondes(c[10]).abs(), secondes(c[11]).abs());
    }

    /** Sources retenues ({@code *} choisie, {@code +} combinée) dont l'authentification est NTS. */
    static int sourcesAuthentifiees(String sources, String authdata) {
        Set<String> nts = lignes(authdata).stream().filter(c -> c.length > 1 && "NTS".equals(c[1]))
                .map(c -> c[0]).collect(Collectors.toSet());
        return (int) lignes(sources).stream()
                .filter(c -> c.length > 2 && RETENUES.contains(c[1]) && nts.contains(c[2])).count();
    }

    static Duration secondes(String valeur) {
        try {
            return Duration.ofNanos(new BigDecimal(valeur).movePointRight(9).setScale(0, RoundingMode.UP).longValueExact());
        } catch (NumberFormatException | ArithmeticException illisible) {
            throw new ReleveImpossible("Durée illisible dans la sortie de chronyc.", illisible);
        }
    }

    private static List<String[]> lignes(String sortie) {
        return sortie.lines().filter(l -> !l.isBlank()).map(l -> l.split(",", -1)).toList();
    }
}
