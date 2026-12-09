package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** VS-174 — transitions du statut : suspension réversible, révocation définitive, motif de suspension réservé. */
class RevocationDomaineTest {

    private static final MotifRevocation COMPROMISSION = new MotifRevocation("compromission-cle", 1);
    private static final MotifRevocation SUSPENSION = new MotifRevocation("suspension", 6);

    @Test
    void un_certificat_en_vigueur_ou_suspendu_se_revoque_une_fois_pour_toutes() {
        assertThatCode(() -> PolitiqueRevocation.exigerRevocable(OptionalInt.empty(), COMPROMISSION)).doesNotThrowAnyException();
        assertThatCode(() -> PolitiqueRevocation.exigerRevocable(OptionalInt.of(6), COMPROMISSION)).doesNotThrowAnyException();
        assertThatThrownBy(() -> PolitiqueRevocation.exigerRevocable(OptionalInt.of(1), COMPROMISSION)).isInstanceOf(RevocationRefusee.class)
                .hasMessage("Certificat déjà révoqué : une révocation est définitive.");
        assertThatThrownBy(() -> PolitiqueRevocation.exigerRevocable(OptionalInt.of(0), COMPROMISSION)).isInstanceOf(RevocationRefusee.class);
        assertThatThrownBy(() -> PolitiqueRevocation.exigerRevocable(OptionalInt.empty(), SUSPENSION)).isInstanceOf(RevocationRefusee.class)
                .hasMessage("La suspension n'est pas un motif de révocation : suspendre le certificat.");
    }

    @Test
    void seul_un_certificat_en_vigueur_se_suspend_et_seul_un_suspendu_se_leve() {
        assertThatCode(() -> PolitiqueRevocation.exigerSuspendable(OptionalInt.empty())).doesNotThrowAnyException();
        assertThatThrownBy(() -> PolitiqueRevocation.exigerSuspendable(OptionalInt.of(6))).isInstanceOf(RevocationRefusee.class)
                .hasMessage("Seul un certificat en vigueur peut être suspendu.");
        assertThatCode(() -> PolitiqueRevocation.exigerSuspendu(OptionalInt.of(6))).doesNotThrowAnyException();
        assertThatThrownBy(() -> PolitiqueRevocation.exigerSuspendu(OptionalInt.empty())).isInstanceOf(RevocationRefusee.class)
                .hasMessage("Le certificat n'est pas suspendu.");
        assertThatThrownBy(() -> PolitiqueRevocation.exigerSuspendu(OptionalInt.of(1))).isInstanceOf(RevocationRefusee.class);
    }

    @Test
    void le_motif_de_suspension_porte_certificate_hold() {
        assertThat(SUSPENSION.estUneSuspension()).isTrue();
        assertThat(COMPROMISSION.estUneSuspension()).isFalse();
        assertThat(new MotifRevocation("x", 7).estUneSuspension()).isFalse();
        assertThat(new MotifRevocation("x", 5).estUneSuspension()).isFalse();
        assertThat(PolitiqueRevocation.SUSPENSION).isEqualTo(6);
        assertThatThrownBy(() -> new MotifRevocation(null, 1)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void la_crl_d_urgence_suit_la_derniere_sans_attendre_la_periode() {
        PolitiqueCrl p = new PolitiqueCrl(Duration.ofHours(12), Duration.ofDays(7));
        Instant t = Instant.parse("2027-01-01T00:00:00Z");
        CrlPubliee premiere = new CrlPubliee(4, t, t.plus(Duration.ofDays(7)));
        assertThat(p.urgente(Optional.empty(), t)).hasValue(new CrlPubliee(1, t, t.plus(Duration.ofDays(7))));
        assertThat(p.urgente(Optional.of(premiere), t)).hasValue(new CrlPubliee(5, t, t.plus(Duration.ofDays(7))));
        assertThat(p.urgente(Optional.of(premiere), t.plusSeconds(1))).hasValue(new CrlPubliee(5, t.plusSeconds(1), t.plusSeconds(1).plus(Duration.ofDays(7))));
        assertThat(p.urgente(Optional.of(premiere), t.minusMillis(1))).isEmpty();
    }
}
