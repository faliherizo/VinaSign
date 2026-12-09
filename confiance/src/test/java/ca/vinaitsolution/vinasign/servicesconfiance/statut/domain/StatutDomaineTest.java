package ca.vinaitsolution.vinasign.servicesconfiance.statut.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.PolitiqueOcsp.Decision;

class StatutDomaineTest {

    private static final Instant T0 = Instant.parse("2027-01-01T00:00:00Z");
    private final PolitiqueOcsp politique = new PolitiqueOcsp(Duration.ofHours(4), 3);

    private static Interrogation pour(String autorite) {
        return new Interrogation(Optional.ofNullable(autorite), BigInteger.TEN);
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 1, 2, 3, 4, 5, 6, 9, 10 })
    void les_raisons_de_la_rfc_5280_sont_acceptees(int raison) {
        assertThat(new Statut.Revoque(T0, raison).raison()).isEqualTo(raison);
    }

    @ParameterizedTest
    @ValueSource(ints = { -1, 7, 8, 11 })
    void une_raison_non_attribuee_ou_sans_objet_en_ocsp_est_refusee(int raison) {
        assertThatThrownBy(() -> new Statut.Revoque(T0, raison)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void les_valeurs_obligatoires_sont_exigees() {
        assertThatThrownBy(() -> new Statut.Revoque(null, 1)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Interrogation(null, BigInteger.ONE)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Interrogation(Optional.empty(), null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Fenetre(null, T0)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Fenetre(T0, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PolitiqueOcsp(null, 1)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void la_fenetre_se_termine_apres_son_debut() {
        assertThatThrownBy(() -> new Fenetre(T0, T0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(politique.fenetre(T0)).isEqualTo(new Fenetre(T0, T0.plus(Duration.ofHours(4))));
    }

    @Test
    void la_validite_d_une_reponse_va_d_une_minute_a_dix_jours() {
        assertThat(new PolitiqueOcsp(Duration.ofMinutes(1), 1).validite()).isEqualTo(Duration.ofMinutes(1));
        assertThat(new PolitiqueOcsp(Duration.ofDays(10), 1).validite()).isEqualTo(Duration.ofDays(10));
        assertThatThrownBy(() -> new PolitiqueOcsp(Duration.ofSeconds(59), 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PolitiqueOcsp(Duration.ofDays(10).plusSeconds(1), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PolitiqueOcsp(Duration.ofHours(1), 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void une_demande_vide_ou_trop_longue_est_malformee() {
        assertThat(politique.decider(List.of())).isEqualTo(new Decision.Refuser(RefusOcsp.DEMANDE_MALFORMEE));
        assertThat(politique.decider(Collections.nCopies(4, pour("signatures"))))
                .isEqualTo(new Decision.Refuser(RefusOcsp.DEMANDE_MALFORMEE));
        assertThat(politique.decider(Collections.nCopies(3, pour("signatures")))).isEqualTo(new Decision.Repondre("signatures"));
    }

    @Test
    void une_ac_non_servie_ou_plusieurs_ac_ne_sont_pas_autorisees_ici() {
        assertThat(politique.decider(List.of(pour(null)))).isEqualTo(new Decision.Refuser(RefusOcsp.NON_AUTORISEE));
        assertThat(politique.decider(List.of(pour("signatures"), pour("infrastructure"))))
                .isEqualTo(new Decision.Refuser(RefusOcsp.NON_AUTORISEE));
        assertThat(politique.decider(List.of(pour("signatures"), pour(null))))
                .isEqualTo(new Decision.Refuser(RefusOcsp.NON_AUTORISEE));
    }
}
