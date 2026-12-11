package ca.vinaitsolution.vinasign.etat;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.etat.application.port.Incidents;
import ca.vinaitsolution.vinasign.etat.domain.Disponibilite;
import ca.vinaitsolution.vinasign.etat.domain.Incident;
import ca.vinaitsolution.vinasign.etat.domain.Intervalle;
import ca.vinaitsolution.vinasign.etat.infrastructure.mesure.MesureParIncidents;
import ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.TypeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * VS-124 — adaptateur par défaut : seuls les incidents dont l'impact porte l'attribut {@code indisponibilite} comptent ;
 * par composant ; un incident ouvert court jusqu'à la fin de la période ; rien avant le début de l'observation.
 */
class MesureParIncidentsTest {

    private static final Instant T = Instant.parse("2026-11-22T12:00:00Z");
    private static final CodeReferentiel IMPACTS = new CodeReferentiel("impact-incident");
    private static final Intervalle JOUR = new Intervalle(T.minus(Duration.ofDays(1)), T);

    private final Incidents incidents = mock(Incidents.class);
    private final Referentiels referentiels = mock(Referentiels.class);

    private static ValeurReferentiel impact(String code, boolean indisponible, boolean actif) {
        return new ValeurReferentiel(new CodeReferentiel(code), Libelles.de(Map.of("fr", code)), 1,
                indisponible ? Map.of("indisponibilite", "true") : Map.of("indisponibilite", "false"), actif);
    }

    private static Incident incident(String impact, List<String> composants, Instant debut, Instant fin) {
        return new Incident(UUID.randomUUID(), Libelles.de(Map.of("fr", "x")), impact, composants, debut, fin, List.of());
    }

    private void impacts(ValeurReferentiel... valeurs) {
        when(referentiels.type(IMPACTS)).thenReturn(Optional.of(new TypeReferentiel(IMPACTS, Libelles.de(Map.of("fr", "i")), List.of(valeurs))));
    }

    @Test
    void seuls_les_impacts_d_indisponibilite_comptent_par_composant() {
        impacts(impact("degrade", false, true), impact("panne", true, true), impact("ancienne-panne", true, false));
        when(incidents.depuis(JOUR.debut())).thenReturn(List.of(
                incident("panne", List.of("api", "portail"), T.minus(Duration.ofHours(3)), T.minus(Duration.ofHours(2))),
                incident("ancienne-panne", List.of("api"), T.minus(Duration.ofMinutes(150)), T.minus(Duration.ofMinutes(90))),
                incident("degrade", List.of("api", "signature"), T.minus(Duration.ofHours(10)), T.minus(Duration.ofHours(5))),
                incident("panne", List.of("signature"), T.minus(Duration.ofMinutes(30)), null)));
        MesureParIncidents mesure = new MesureParIncidents(incidents, referentiels, Instant.EPOCH);

        Map<String, Disponibilite> m = mesure.mesurer(List.of("api", "portail", "signature", "notifications"), JOUR);

        assertEquals("incidents-publies", mesure.methode());
        assertEquals(List.of("api", "portail", "signature", "notifications"), List.copyOf(m.keySet()), "chaque composant demandé, dans l'ordre");
        assertEquals(Duration.ofMinutes(90), m.get("api").indisponible(), "3 h → 1 h 30 fusionné ; impact retiré compté ; dégradé ignoré");
        assertEquals(Duration.ofHours(1), m.get("portail").indisponible());
        assertEquals(Duration.ofMinutes(30), m.get("signature").indisponible(), "incident ouvert : jusqu'à la fin de la période");
        assertEquals(Duration.ZERO, m.get("notifications").indisponible());
        assertEquals(JOUR, m.get("api").periode());
    }

    @Test
    void l_observation_commence_a_la_date_configuree() {
        impacts(impact("panne", true, true));
        Instant debut = T.minus(Duration.ofHours(6));
        when(incidents.depuis(debut)).thenReturn(List.of(incident("panne", List.of("api"), T.minus(Duration.ofHours(8)), T.minus(Duration.ofHours(5))),
                incident("panne", List.of("api"), T.plusSeconds(60), null)));
        Disponibilite api = new MesureParIncidents(incidents, referentiels, debut).mesurer(List.of("api"), JOUR).get("api");
        assertEquals(new Intervalle(debut, T), api.periode());
        assertEquals(Duration.ofHours(1), api.indisponible(), "bornée au début de l'observation ; un incident daté après la fin ne compte pas");

        when(incidents.depuis(T)).thenReturn(List.of());
        Disponibilite futur = new MesureParIncidents(incidents, referentiels, T.plusSeconds(3600)).mesurer(List.of("api"), JOUR).get("api");
        assertEquals(new Intervalle(T, T), futur.periode(), "observation pas encore commencée : aucune donnée");
        assertEquals(Optional.empty(), futur.pourcentage());
    }

    @Test
    void sans_referentiel_des_impacts_aucun_incident_ne_compte() {
        when(referentiels.type(IMPACTS)).thenReturn(Optional.empty());
        when(incidents.depuis(JOUR.debut())).thenReturn(List.of(incident("panne", List.of("api"), JOUR.debut(), T)));
        assertEquals(Duration.ZERO, new MesureParIncidents(incidents, referentiels, Instant.EPOCH).mesurer(List.of("api"), JOUR).get("api").indisponible());
    }
}
