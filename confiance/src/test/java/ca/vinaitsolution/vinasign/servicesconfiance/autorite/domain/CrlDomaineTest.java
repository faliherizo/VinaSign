package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class CrlDomaineTest {

    private static final Instant T0 = Instant.parse("2027-01-01T00:00:00Z");
    private static final Duration PERIODE = Duration.ofHours(12);
    private static final Duration VALIDITE = Duration.ofDays(7);
    private final PolitiqueCrl politique = new PolitiqueCrl(PERIODE, VALIDITE);

    @Test
    void la_premiere_crl_porte_le_numero_1_et_vaut_la_validite() {
        assertThat(politique.prochaine(Optional.empty(), T0)).hasValue(new CrlPubliee(1, T0, T0.plus(VALIDITE)));
    }

    @Test
    void aucune_crl_avant_la_fin_de_la_periode_puis_le_numero_suivant_exactement_a_l_echeance() {
        Optional<CrlPubliee> derniere = Optional.of(new CrlPubliee(41, T0, T0.plus(VALIDITE)));
        assertThat(politique.prochaine(derniere, T0.plus(PERIODE).minusNanos(1))).isEmpty();
        Instant echeance = T0.plus(PERIODE);
        assertThat(politique.prochaine(derniere, echeance)).hasValue(new CrlPubliee(42, echeance, echeance.plus(VALIDITE)));
    }

    @Test
    void une_horloge_revenue_en_arriere_suspend_la_publication() {
        Optional<CrlPubliee> derniere = Optional.of(new CrlPubliee(3, T0, T0.plus(VALIDITE)));
        assertThat(politique.prochaine(derniere, T0.minus(Duration.ofDays(1)))).isEmpty();
    }

    @Test
    void la_validite_depasse_strictement_une_periode_strictement_positive() {
        assertThatThrownBy(() -> new PolitiqueCrl(Duration.ZERO, VALIDITE)).hasMessageContaining("strictement positive");
        assertThatThrownBy(() -> new PolitiqueCrl(Duration.ofHours(-1), VALIDITE)).hasMessageContaining("strictement positive");
        assertThatThrownBy(() -> new PolitiqueCrl(PERIODE, PERIODE)).hasMessageContaining("dépasse sa période");
        assertThat(new PolitiqueCrl(PERIODE, PERIODE.plusNanos(1)).validite()).isEqualTo(PERIODE.plusNanos(1));
        assertThatThrownBy(() -> new PolitiqueCrl(null, VALIDITE)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PolitiqueCrl(PERIODE, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void une_crl_commence_a_1_et_finit_apres_son_debut() {
        assertThat(new CrlPubliee(1, T0, T0.plusNanos(1)).numero()).isEqualTo(1);
        assertThatThrownBy(() -> new CrlPubliee(0, T0, T0.plusSeconds(1))).hasMessageContaining("à partir de 1");
        assertThatThrownBy(() -> new CrlPubliee(1, T0, T0)).hasMessageContaining("nextUpdate suit thisUpdate");
        assertThatThrownBy(() -> new CrlPubliee(1, null, T0)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new CrlPubliee(1, T0, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void seul_le_motif_non_specifie_n_est_pas_porte() {
        assertThat(new CertificatRevoque(BigInteger.TEN, T0, 0).porteUnMotif()).isFalse();
        assertThat(new CertificatRevoque(BigInteger.TEN, T0, 1).porteUnMotif()).isTrue();
        assertThatThrownBy(() -> new CertificatRevoque(null, T0, 1)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new CertificatRevoque(BigInteger.TEN, null, 1)).isInstanceOf(NullPointerException.class);
    }
}
