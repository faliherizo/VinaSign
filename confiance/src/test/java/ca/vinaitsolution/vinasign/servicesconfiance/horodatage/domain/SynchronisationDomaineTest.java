package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class SynchronisationDomaineTest {

    private static final Instant T = Instant.parse("2026-12-06T12:00:00Z");
    private static final ExigenceSynchronisation EXIGENCE = new ExigenceSynchronisation(3, Duration.ofMinutes(1));

    private static ReleveSynchronisation releve(Instant le, boolean synchronisee, int sources) {
        return new ReleveSynchronisation(le, synchronisee, Duration.ofMillis(-2), Duration.ofMillis(1), Duration.ofMillis(4), sources);
    }

    @Test
    void la_borne_d_erreur_est_le_decalage_absolu_plus_la_dispersion_plus_la_moitie_du_delai() {
        assertThat(releve(T, true, 3).borneErreur()).isEqualTo(Duration.ofMillis(5));
        assertThat(new ReleveSynchronisation(T, true, Duration.ofMillis(2), Duration.ZERO, Duration.ZERO, 0).borneErreur())
                .isEqualTo(Duration.ofMillis(2));
    }

    @Test
    void un_releve_ne_porte_ni_dispersion_ni_delai_ni_nombre_de_sources_negatifs() {
        Duration negatif = Duration.ofNanos(-1);
        assertThatThrownBy(() -> new ReleveSynchronisation(T, true, Duration.ZERO, negatif, Duration.ZERO, 3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReleveSynchronisation(T, true, Duration.ZERO, Duration.ZERO, negatif, 3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReleveSynchronisation(T, true, Duration.ZERO, Duration.ZERO, Duration.ZERO, -1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReleveSynchronisation(null, true, Duration.ZERO, Duration.ZERO, Duration.ZERO, 3))
                .hasMessageContaining("instant");
        assertThatThrownBy(() -> new ReleveSynchronisation(T, true, null, Duration.ZERO, Duration.ZERO, 3)).hasMessageContaining("décalage");
        assertThatThrownBy(() -> new ReleveSynchronisation(T, true, Duration.ZERO, null, Duration.ZERO, 3)).hasMessageContaining("dispersion");
        assertThatThrownBy(() -> new ReleveSynchronisation(T, true, Duration.ZERO, Duration.ZERO, null, 3)).hasMessageContaining("délai");
    }

    @Test
    void l_exigence_demande_au_moins_trois_sources_et_une_fraicheur_positive() {
        assertThat(new ExigenceSynchronisation(3, Duration.ofNanos(1)).sourcesMinimales()).isEqualTo(3);
        assertThatThrownBy(() -> new ExigenceSynchronisation(2, Duration.ofMinutes(1))).hasMessageContaining("Au moins 3");
        assertThatThrownBy(() -> new ExigenceSynchronisation(3, Duration.ZERO)).hasMessageContaining("Fraîcheur");
        assertThatThrownBy(() -> new ExigenceSynchronisation(3, Duration.ofSeconds(-1))).hasMessageContaining("Fraîcheur");
        assertThatThrownBy(() -> new ExigenceSynchronisation(3, null)).hasMessageContaining("fraîcheur");
    }

    @Test
    void un_releve_synchronise_recent_sur_assez_de_sources_etablit_l_ecart() {
        assertThat(EXIGENCE.ecart(releve(T, true, 3), T)).contains(Duration.ofMillis(5));
        assertThat(EXIGENCE.ecart(releve(T, true, 4), T.plus(Duration.ofMinutes(1)))).contains(Duration.ofMillis(5));
    }

    @Test
    void sans_synchronisation_avec_trop_peu_de_sources_ou_un_releve_perime_ou_futur_l_ecart_est_inconnu() {
        assertThat(EXIGENCE.ecart(releve(T, false, 3), T)).isEmpty();
        assertThat(EXIGENCE.ecart(releve(T, true, 2), T)).isEmpty();
        assertThat(EXIGENCE.ecart(releve(T, true, 3), T.plus(Duration.ofMinutes(1)).plusNanos(1))).isEmpty();
        assertThat(EXIGENCE.ecart(releve(T, true, 3), T.minusNanos(1))).isEmpty();
    }

    @Test
    void la_politique_juge_fiable_un_ecart_mesure_dans_la_tolerance_seulement() {
        var production = new PolitiqueHorodatage("1.2.3", java.util.Set.of("2.16.840.1.101.3.4.2.1"), Duration.ofSeconds(1),
                Duration.ofMillis(100), false);
        assertThat(production.horlogeFiable(new MesureHorloge(T, java.util.Optional.of(Duration.ofMillis(100))))).isTrue();
        assertThat(production.horlogeFiable(new MesureHorloge(T, java.util.Optional.of(Duration.ofMillis(-101))))).isFalse();
        assertThat(production.horlogeFiable(new MesureHorloge(T, java.util.Optional.empty()))).isFalse();
    }
}
