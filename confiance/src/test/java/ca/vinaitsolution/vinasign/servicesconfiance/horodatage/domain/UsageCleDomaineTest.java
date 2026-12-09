package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class UsageCleDomaineTest {

    private static final Instant T = Instant.parse("2026-12-06T12:00:00Z");

    private static PeriodeUsageCle periode(String unite, int debutH, int finUsageH) {
        return new PeriodeUsageCle(unite, T.plusSeconds(debutH * 3600L), T.plusSeconds(finUsageH * 3600L), T.plusSeconds(100 * 3600L));
    }

    @Test
    void la_periode_d_usage_finit_strictement_avant_la_validite_du_certificat() {
        var p = PeriodeUsageCle.depuisValidite("a", T, T.plus(Duration.ofDays(3)), Duration.ofDays(1));
        assertThat(p.finUsage()).isEqualTo(T.plus(Duration.ofDays(1)));
        assertThatThrownBy(() -> PeriodeUsageCle.depuisValidite("a", T, T.plus(Duration.ofDays(3)), Duration.ofDays(3)))
                .hasMessageContaining("doit finir avant la fin de validité");
        assertThatThrownBy(() -> new PeriodeUsageCle("a", T, T, T.plusSeconds(1))).hasMessageContaining("période d'usage vide");
        assertThatThrownBy(() -> new PeriodeUsageCle("a", T, T.minusSeconds(1), T.plusSeconds(1))).hasMessageContaining("vide");
        assertThatThrownBy(() -> new PeriodeUsageCle(null, T, T, T)).hasMessageContaining("unité");
        assertThatThrownBy(() -> new PeriodeUsageCle("a", null, T, T)).hasMessageContaining("début");
        assertThatThrownBy(() -> new PeriodeUsageCle("a", T, null, T)).hasMessageContaining("fin d'usage");
        assertThatThrownBy(() -> new PeriodeUsageCle("a", T, T, null)).hasMessageContaining("fin de validité");
    }

    @Test
    void la_periode_couvre_son_debut_et_exclut_sa_fin() {
        var p = periode("a", 0, 10);
        assertThat(p.couvre(T)).isTrue();
        assertThat(p.couvre(T.minusNanos(1))).isFalse();
        assertThat(p.couvre(T.plusSeconds(36_000).minusNanos(1))).isTrue();
        assertThat(p.couvre(T.plusSeconds(36_000))).isFalse();
    }

    @Test
    void pendant_le_chevauchement_la_plus_recente_signe_et_hors_de_toute_periode_aucune() {
        var parc = new ParcUnites(List.of(periode("ancienne", 0, 10), periode("nouvelle", 8, 20)));
        assertThat(parc.active(T.plusSeconds(7 * 3600L))).map(PeriodeUsageCle::unite).contains("ancienne");
        assertThat(parc.active(T.plusSeconds(8 * 3600L))).map(PeriodeUsageCle::unite).contains("nouvelle");
        assertThat(parc.active(T.plusSeconds(12 * 3600L))).map(PeriodeUsageCle::unite).contains("nouvelle");
        assertThat(parc.active(T.plusSeconds(20 * 3600L))).isEmpty();
        assertThat(parc.active(T.minusSeconds(1))).isEmpty();
        assertThat(new ParcUnites(List.of(periode("nouvelle", 8, 20), periode("ancienne", 0, 10))).active(T.plusSeconds(9 * 3600L)))
                .map(PeriodeUsageCle::unite).contains("nouvelle");
    }

    @Test
    void un_parc_compte_au_moins_une_unite_et_des_codes_distincts() {
        assertThatThrownBy(() -> new ParcUnites(List.of())).hasMessageContaining("Au moins une");
        assertThatThrownBy(() -> new ParcUnites(List.of(periode("a", 0, 1), periode("a", 1, 2)))).hasMessageContaining("même code");
    }
}
