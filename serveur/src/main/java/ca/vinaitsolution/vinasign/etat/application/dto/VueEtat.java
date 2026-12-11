package ca.vinaitsolution.vinasign.etat.application.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Page d'état (VS-124) : impact global courant, impact de chaque composant, incidents ouverts et historique, disponibilité
 * mesurée de chaque composant pour chaque objectif mesurable. Les codes (impact, composant, phase, objectif, méthode) se
 * traduisent par les référentiels publics ; les textes sont rendus dans toutes leurs langues.
 */
public record VueEtat(String impact, Map<String, String> composants, List<VueIncident> incidents, Instant le, List<VueMesure> mesures) {

    public record VueIncident(UUID id, Map<String, String> titre, String impact, List<String> composants, Instant debut, Instant fin,
                              List<VueMiseAJour> misesAJour) {
    }

    public record VueMiseAJour(String phase, Map<String, String> message, Instant le) {
    }

    /**
     * Disponibilité mesurée d'un composant pour un objectif : {@code periode} est celle de l'objectif (ISO 8601),
     * {@code debut}-{@code fin} la période réellement observée, {@code methode} le code de la méthode (référentiel
     * methode-mesure). {@code mesure} (pourcentage, trois décimales tronquées) et {@code atteint} sont absents quand la
     * source n'a aucune donnée sur la période.
     */
    public record VueMesure(String objectif, String composant, String periode, String methode, Instant debut, Instant fin,
                            BigDecimal mesure, Boolean atteint) {
    }
}
