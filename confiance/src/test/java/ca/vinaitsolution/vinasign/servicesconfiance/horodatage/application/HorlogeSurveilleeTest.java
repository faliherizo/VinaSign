package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ReleveurSynchronisation.ReleveImpossible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ExigenceSynchronisation;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HorlogeSurveilleeTest {

    private static final PolitiqueHorodatage PRODUCTION = new PolitiqueHorodatage("1.2.3", Set.of("2.16.840.1.101.3.4.2.1"),
            Duration.ofSeconds(1), Duration.ofMillis(100), false);

    private Instant maintenant = Instant.parse("2026-12-06T12:00:00Z");
    private ReleveSynchronisation prochain;
    private final List<ReleveSynchronisation> conserves = new ArrayList<>();
    private final List<Optional<Duration>> alertes = new ArrayList<>();
    private final Clock horloge = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            return maintenant;
        }
    };
    private final HorlogeSurveillee surveillee = new HorlogeSurveillee(new HorlogeSurveillee.Sources(() -> {
        if (prochain == null) {
            throw new ReleveImpossible("muet");
        }
        return prochain;
    }, conserves::add, alertes::add), new ExigenceSynchronisation(3, Duration.ofMinutes(1)), PRODUCTION, horloge);

    private ReleveSynchronisation releve(long decalageMs) {
        return new ReleveSynchronisation(maintenant, true, Duration.ofMillis(decalageMs), Duration.ZERO, Duration.ZERO, 3);
    }

    @Test
    void avant_tout_releve_l_ecart_est_inconnu() {
        assertThat(surveillee.mesurer().ecart()).isEmpty();
        assertThat(surveillee.mesurer().instant()).isEqualTo(maintenant);
    }

    @Test
    void chaque_releve_est_conserve_et_fixe_l_ecart_servi() {
        prochain = releve(5);
        surveillee.surveiller();
        assertThat(conserves).containsExactly(prochain);
        assertThat(surveillee.mesurer().ecart()).contains(Duration.ofMillis(5));
        assertThat(alertes).isEmpty();
    }

    @Test
    void un_releve_impossible_laisse_vieillir_le_precedent_jusqu_a_l_ecart_inconnu_et_l_alerte() {
        prochain = releve(5);
        surveillee.surveiller();
        prochain = null;
        maintenant = maintenant.plusSeconds(30);
        surveillee.surveiller();
        assertThat(surveillee.mesurer().ecart()).contains(Duration.ofMillis(5));
        assertThat(alertes).isEmpty();
        maintenant = maintenant.plusSeconds(31);
        surveillee.surveiller();
        assertThat(surveillee.mesurer().ecart()).isEmpty();
        assertThat(alertes).containsExactly(Optional.empty());
        assertThat(conserves).hasSize(1);
    }

    @Test
    void l_alerte_est_levee_au_passage_hors_tolerance_une_seule_fois_puis_de_nouveau_apres_retour() {
        prochain = releve(150);
        surveillee.surveiller();
        surveillee.surveiller();
        assertThat(alertes).containsExactly(Optional.of(Duration.ofMillis(150)));
        prochain = releve(50);
        surveillee.surveiller();
        prochain = releve(-120);
        surveillee.surveiller();
        assertThat(alertes).containsExactly(Optional.of(Duration.ofMillis(150)), Optional.of(Duration.ofMillis(120)));
    }

    @Test
    void la_supervision_lit_le_dernier_releve_et_l_instant_du_passage_hors_tolerance_jusqu_au_retour() {
        assertThat(surveillee.dernierReleve()).isEmpty();
        assertThat(surveillee.horsToleranceDepuis()).isEmpty();
        prochain = releve(150);
        Instant passage = maintenant;
        surveillee.surveiller();
        assertThat(surveillee.dernierReleve()).contains(prochain);
        maintenant = maintenant.plusSeconds(10);
        prochain = releve(160);
        surveillee.surveiller();
        assertThat(surveillee.horsToleranceDepuis()).contains(passage);
        prochain = releve(20);
        surveillee.surveiller();
        assertThat(surveillee.horsToleranceDepuis()).isEmpty();
        assertThat(surveillee.dernierReleve()).contains(prochain);
    }
}
