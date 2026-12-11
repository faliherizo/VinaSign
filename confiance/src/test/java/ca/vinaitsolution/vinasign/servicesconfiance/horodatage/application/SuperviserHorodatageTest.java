package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.InventaireUnites;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ObservationSources;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ReleveurSynchronisation.ReleveImpossible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SuiviHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.EtatEmission;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.EtatSource;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.FenetreLatences;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MesureHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PeriodeUsageCle;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.SourceTemps;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** VS-161, VS-164 : la supervision de VinaSign Time assemble horloge, sources, latences et unités sans jamais tomber. */
class SuperviserHorodatageTest {

    private static final PolitiqueHorodatage PRODUCTION = new PolitiqueHorodatage("1.2.3", Set.of("2.16.840.1.101.3.4.2.1"),
            Duration.ofSeconds(1), Duration.ofMillis(100), false);

    private Instant maintenant = Instant.parse("2026-12-06T12:00:00Z");
    private final Clock horloge = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            return maintenant;
        }
    };

    private Optional<Duration> ecart = Optional.empty();
    private Optional<ReleveSynchronisation> releve = Optional.empty();
    private Optional<Instant> horsTolerance = Optional.empty();
    private ObservationSources sources = List::of;
    private final MesureLatences latences = new MesureLatences(new FenetreLatences(Duration.ofHours(1), 10), horloge);

    private final SuiviHorloge suivi = new SuiviHorloge() {
        @Override
        public Optional<ReleveSynchronisation> dernierReleve() {
            return releve;
        }

        @Override
        public Optional<Instant> horsToleranceDepuis() {
            return horsTolerance;
        }
    };

    private SuperviserHorodatage superviser(InventaireUnites unites) {
        return new SuperviserHorodatage(new SuperviserHorodatage.Mesures(() -> new MesureHorloge(maintenant, ecart), suivi,
                () -> sources.sources(), latences), PRODUCTION, unites, horloge);
    }

    @Test
    void sans_releve_l_etat_est_inconnu_et_les_sources_vides_mais_lues() {
        SuperviserHorodatage.Etat etat = superviser(List::of).etat();
        assertThat(etat.horloge().emission()).isEqualTo(EtatEmission.INCONNU);
        assertThat(etat.horloge().releve()).isEmpty();
        assertThat(etat.horloge().tolerance()).isEqualTo(Duration.ofMillis(100));
        assertThat(etat.sources()).isEqualTo(new SuperviserHorodatage.Sources(List.of(), true));
        assertThat(etat.latences().fenetre()).isEqualTo(Duration.ofHours(1));
        assertThat(etat.latences().resume().demandes()).isZero();
    }

    @Test
    void hors_tolerance_la_tsa_refuse_et_la_supervision_dit_depuis_quand() {
        releve = Optional.of(new ReleveSynchronisation(maintenant, true, Duration.ofMillis(150), Duration.ZERO, Duration.ZERO, 3));
        ecart = Optional.of(Duration.ofMillis(150));
        horsTolerance = Optional.of(maintenant.minusSeconds(60));
        SourceTemps nts = new SourceTemps("192.0.2.1", true, Optional.of(Duration.ofMillis(1)), EtatSource.RETENUE);
        sources = () -> List.of(nts);
        SuperviserHorodatage.Etat etat = superviser(List::of).etat();
        assertThat(etat.horloge().emission()).isEqualTo(EtatEmission.REFUSE);
        assertThat(etat.horloge().releve()).isEqualTo(releve);
        assertThat(etat.horloge().horsToleranceDepuis()).isEqualTo(horsTolerance);
        assertThat(etat.sources().detail()).containsExactly(nts);
    }

    @Test
    void chrony_muet_ne_fait_pas_tomber_la_supervision_le_detail_manque_seulement() {
        ecart = Optional.of(Duration.ofMillis(5));
        sources = () -> {
            throw new ReleveImpossible("muet");
        };
        SuperviserHorodatage.Etat etat = superviser(List::of).etat();
        assertThat(etat.horloge().emission()).isEqualTo(EtatEmission.EMET);
        assertThat(etat.sources()).isEqualTo(new SuperviserHorodatage.Sources(List.of(), false));
    }

    @Test
    void une_unite_est_en_service_pendant_sa_periode_d_usage_seulement() {
        InventaireUnites.Unite courante = new InventaireUnites.Unite(new PeriodeUsageCle("courante", maintenant.minusSeconds(10),
                maintenant.plusSeconds(10), maintenant.plusSeconds(20)), "CN=TSA", "Module PKCS#11");
        InventaireUnites.Unite ancienne = new InventaireUnites.Unite(new PeriodeUsageCle("ancienne", maintenant.minusSeconds(30),
                maintenant, maintenant.plusSeconds(20)), "CN=TSA ancienne", "Module PKCS#11");
        assertThat(superviser(() -> List.of(courante, ancienne)).unites()).containsExactly(
                new SuperviserHorodatage.Unite(courante, true), new SuperviserHorodatage.Unite(ancienne, false));
        assertThatThrownBy(() -> new InventaireUnites.Unite(courante.periode(), "CN=TSA", null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void chaque_demande_est_mesuree_a_l_horloge_injectee_meme_quand_elle_echoue() {
        String reponse = latences.mesurer(() -> {
            maintenant = maintenant.plusMillis(40);
            return "jeton";
        });
        assertThat(reponse).isEqualTo("jeton");
        assertThatThrownBy(() -> latences.mesurer(() -> {
            maintenant = maintenant.plusMillis(80);
            throw new IllegalStateException("refus");
        })).hasMessage("refus");
        FenetreLatences.Resume resume = latences.resume();
        assertThat(resume.demandes()).isEqualTo(2);
        assertThat(resume.p95()).hasValue(Duration.ofMillis(80));
        assertThat(latences.fenetre()).isEqualTo(Duration.ofHours(1));
    }
}
