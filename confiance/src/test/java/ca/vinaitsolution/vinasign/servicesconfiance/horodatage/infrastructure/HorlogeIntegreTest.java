package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.HorlogeSurveillee;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SourceDeTemps;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.jdbc.ConservationRelevesJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class HorlogeIntegreTest extends ServiceEssai {

    @Autowired
    SourceDeTemps temps;

    @Autowired
    HorlogeSurveillee surveillee;

    @Autowired
    SurveillanceHorlogePlanifiee planifiee;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    ConsignerOperation consigner;

    @Test
    void avec_chronyc_configure_la_tsa_sert_l_ecart_mesure_par_chrony() {
        assertThat(temps).isSameAs(surveillee);
        planifiee.relever();
        assertThat(temps.mesurer().ecart()).contains(Duration.ofNanos(502_000));
        Map<String, Object> dernier = jdbc.sql("select synchronisee, decalage_ns, dispersion_racine_ns, sources_authentifiees "
                + "from releve_horloge order by id desc limit 1").query().singleRow();
        assertThat(dernier).containsEntry("synchronisee", true).containsEntry("decalage_ns", -2000L)
                .containsEntry("dispersion_racine_ns", 500_000L).containsEntry("sources_authentifiees", 3);
    }

    @Test
    void les_releves_se_conservent_en_ajout_seulement() {
        Instant le = Instant.now().truncatedTo(ChronoUnit.MICROS);
        new ConservationRelevesJdbc(jdbc).conserver(new ReleveSynchronisation(le, false, Duration.ofNanos(7), Duration.ofNanos(8),
                Duration.ofNanos(9), 1));
        Map<String, Object> ligne = jdbc.sql("select le, delai_racine_ns from releve_horloge order by id desc limit 1").query().singleRow();
        assertThat(((java.sql.Timestamp) ligne.get("le")).toInstant()).isEqualTo(le);
        assertThat(ligne).containsEntry("delai_racine_ns", 9L);
        assertThatThrownBy(() -> jdbc.sql("update releve_horloge set sources_authentifiees = 9").update()).hasMessageContaining("ajout seulement");
        assertThatThrownBy(() -> jdbc.sql("delete from releve_horloge").update()).hasMessageContaining("ajout seulement");
    }

    @Test
    void l_alerte_d_horloge_est_consignee_au_journal_sans_autre_detail_que_l_ecart() {
        var alerte = new JournalHorlogeConsigne(consigner);
        alerte.horsTolerance(Optional.of(Duration.ofMillis(150)));
        assertThat(derniereOperation()).containsEntry("operation", "horloge-hors-tolerance").containsEntry("objet", "horloge:tsa")
                .containsEntry("details", "ecart=PT0.15S");
        alerte.horsTolerance(Optional.empty());
        assertThat(derniereOperation()).containsEntry("details", "ecart=inconnu");
    }

    @Test
    void sans_chronyc_l_horloge_n_est_pas_surveillee() {
        Instant t = Instant.parse("2026-12-06T12:00:00Z");
        var source = new HorodatageConfiguration().horlogeNonSurveillee(Clock.fixed(t, ZoneOffset.UTC));
        assertThat(source).isInstanceOf(HorlogeNonSurveillee.class);
        assertThat(source.mesurer().ecart()).isEmpty();
    }

    private Map<String, Object> derniereOperation() {
        return jdbc.sql("select operation, objet, details from journal_operation order by rang desc limit 1").query().singleRow();
    }
}
