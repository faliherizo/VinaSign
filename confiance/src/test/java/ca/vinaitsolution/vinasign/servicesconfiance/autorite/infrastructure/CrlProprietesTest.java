package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.PublierCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiqueCrl;

class CrlProprietesTest {

    private static final CadenceCrl CADENCE = new CadenceCrl(Duration.ofHours(12), Duration.ofDays(7));

    @Test
    void chaque_cadence_devient_la_politique_de_son_ac_en_ligne() {
        CrlProprietes p = new CrlProprietes(Duration.ofMinutes(5), Map.of("signatures", CADENCE));
        assertThat(p.verification()).isEqualTo(Duration.ofMinutes(5));
        assertThat(p.autorites()).containsEntry("signatures", CADENCE);
        assertThat(p.politiques(Set.of("signatures", "infrastructure")))
                .containsExactly(Map.entry("signatures", new PolitiqueCrl(Duration.ofHours(12), Duration.ofDays(7))));
    }

    @Test
    void une_cadence_pour_une_ac_hors_ligne_empeche_le_demarrage() {
        CrlProprietes p = new CrlProprietes(Duration.ofMinutes(5), Map.of("racine", CADENCE, "signatures", CADENCE, "autre", CADENCE));
        assertThatThrownBy(() -> p.politiques(Set.of("signatures"))).isInstanceOf(IllegalStateException.class)
                .hasMessageEndingWith("pas en ligne : [autre, racine].");
    }

    @Test
    void sans_cadence_aucune_politique_et_l_intervalle_est_strictement_positif() {
        assertThat(new CrlProprietes(Duration.ofNanos(1), null).politiques(Set.of())).isEmpty();
        assertThatThrownBy(() -> new CrlProprietes(null, Map.of())).hasMessageContaining("strictement positif");
        assertThatThrownBy(() -> new CrlProprietes(Duration.ZERO, Map.of())).hasMessageContaining("strictement positif");
        assertThatThrownBy(() -> new CrlProprietes(Duration.ofSeconds(-1), Map.of())).hasMessageContaining("strictement positif");
    }

    @Test
    void la_verification_planifiee_publie_toutes_les_crl_dues() {
        AtomicInteger appels = new AtomicInteger();
        PublierCrl publier = new PublierCrl(Map.of(), null, null, new PublierCrl.Sources((a, i) -> List.of(),
                (a, c) -> { }, Clock.systemUTC())) {
            @Override
            public List<CrlPubliee> publierTout() {
                appels.incrementAndGet();
                return List.of();
            }
        };
        new PublicationCrlPlanifiee(publier).verifier();
        assertThat(appels).hasValue(1);
    }
}
