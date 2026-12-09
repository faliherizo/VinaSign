package ca.vinaitsolution.vinasign.signature.domain.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.signature.domain.validation.ConstatsSignature.Statut;
import ca.vinaitsolution.vinasign.signature.domain.validation.ConstatsSignature.Validite;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** VS-192 : décisions du processus d'ETSI EN 319 102-1, une par règle, bornes comprises. */
class ProcessusValidationTest {

    private static final Instant DEBUT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant FIN = Instant.parse("2027-01-01T00:00:00Z");
    private static final Instant SIGNEE = Instant.parse("2026-06-01T00:00:00Z");
    private static final Instant APRES_FIN = Instant.parse("2030-01-01T00:00:00Z");

    private static ConstatsSignature constats(Statut statut, Optional<Instant> poe) {
        return new ConstatsSignature(true, true, true, true, new Validite(DEBUT, FIN), statut, poe);
    }

    private static ResultatValidation valider(Statut statut, Optional<Instant> poe, Instant maintenant) {
        return ProcessusValidation.valider(constats(statut, poe), maintenant);
    }

    private static Optional<SousIndication> sous(ResultatValidation r) {
        return r.sousIndication();
    }

    @Test
    void une_signature_saine_dans_la_periode_est_reussie() {
        ResultatValidation r = valider(Statut.bon(), Optional.empty(), SIGNEE);
        assertThat(r.indication()).isEqualTo(Indication.TOTAL_PASSED);
        assertThat(r.sousIndication()).isEmpty();
        assertThat(valider(Statut.bon(), Optional.empty(), DEBUT).indication()).as("premier instant de validité").isEqualTo(Indication.TOTAL_PASSED);
        assertThat(valider(Statut.bon(), Optional.empty(), FIN).indication()).as("dernier instant de validité").isEqualTo(Indication.TOTAL_PASSED);
    }

    @Test
    void la_validation_de_base_echoue_dans_l_ordre_format_empreinte_cryptographie_chaine() {
        Validite v = new Validite(DEBUT, FIN);
        assertThat(sous(ProcessusValidation.valider(new ConstatsSignature(false, false, false, false, v, Statut.bon(), Optional.empty()), SIGNEE)))
                .contains(SousIndication.FORMAT_FAILURE);
        assertThat(sous(ProcessusValidation.valider(new ConstatsSignature(true, false, false, false, v, Statut.bon(), Optional.empty()), SIGNEE)))
                .contains(SousIndication.HASH_FAILURE);
        assertThat(sous(ProcessusValidation.valider(new ConstatsSignature(true, true, false, false, v, Statut.bon(), Optional.empty()), SIGNEE)))
                .contains(SousIndication.SIG_CRYPTO_FAILURE);
        ResultatValidation chaine = ProcessusValidation.valider(new ConstatsSignature(true, true, true, false, v, Statut.bon(), Optional.empty()), SIGNEE);
        assertThat(chaine.indication()).isEqualTo(Indication.INDETERMINATE);
        assertThat(sous(chaine)).contains(SousIndication.NO_CERTIFICATE_CHAIN_FOUND);
    }

    @Test
    void sans_donnee_de_revocation_la_decision_est_reportee() {
        assertThat(sous(valider(Statut.inconnu(), Optional.of(SIGNEE), SIGNEE))).contains(SousIndication.TRY_LATER);
    }

    @Test
    void une_revocation_posterieure_a_la_preuve_d_existence_ne_compte_pas() {
        Instant revocation = SIGNEE.plusSeconds(1);
        assertThat(valider(Statut.revoque(revocation), Optional.of(SIGNEE), APRES_FIN).indication()).isEqualTo(Indication.TOTAL_PASSED);
    }

    @Test
    void une_revocation_anterieure_ou_simultanee_a_la_preuve_reste_indeterminee() {
        assertThat(sous(valider(Statut.revoque(SIGNEE), Optional.of(SIGNEE), SIGNEE))).contains(SousIndication.REVOKED_NO_POE);
        ResultatValidation r = valider(Statut.revoque(SIGNEE.minusSeconds(1)), Optional.of(SIGNEE), APRES_FIN);
        assertThat(r.indication()).isEqualTo(Indication.INDETERMINATE);
        assertThat(sous(r)).contains(SousIndication.REVOKED_NO_POE);
    }

    @Test
    void sans_preuve_d_existence_une_revocation_passee_est_indeterminee_et_une_revocation_future_ignoree() {
        assertThat(sous(valider(Statut.revoque(SIGNEE), Optional.empty(), SIGNEE))).contains(SousIndication.REVOKED_NO_POE);
        assertThat(valider(Statut.revoque(SIGNEE.plusSeconds(1)), Optional.empty(), SIGNEE).indication()).isEqualTo(Indication.TOTAL_PASSED);
    }

    @Test
    void un_certificat_expire_est_sauve_par_une_preuve_d_existence_dans_sa_periode() {
        assertThat(valider(Statut.bon(), Optional.of(SIGNEE), APRES_FIN).indication()).isEqualTo(Indication.TOTAL_PASSED);
        assertThat(sous(valider(Statut.bon(), Optional.empty(), APRES_FIN))).contains(SousIndication.OUT_OF_BOUNDS_NO_POE);
        assertThat(sous(valider(Statut.bon(), Optional.of(FIN.plusMillis(1)), APRES_FIN))).contains(SousIndication.OUT_OF_BOUNDS_NO_POE);
        assertThat(sous(valider(Statut.bon(), Optional.of(DEBUT.minusMillis(1)), SIGNEE))).contains(SousIndication.NOT_YET_VALID);
    }

    @Test
    void chaque_sous_indication_n_accompagne_que_son_indication() {
        for (SousIndication s : SousIndication.values()) {
            assertThat(ResultatValidation.echec(s).indication()).isEqualTo(s.indication());
            Arrays.stream(Indication.values()).filter(i -> i != s.indication()).forEach(i ->
                    assertThatThrownBy(() -> new ResultatValidation(i, Optional.of(s))).isInstanceOf(IllegalArgumentException.class));
        }
        assertThatThrownBy(() -> new ResultatValidation(Indication.INDETERMINATE, Optional.empty())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ResultatValidation(Indication.TOTAL_FAILED, Optional.empty())).isInstanceOf(IllegalArgumentException.class);
        assertThat(ResultatValidation.reussie().sousIndication()).isEmpty();
    }

    @Test
    void les_codes_sont_ceux_des_referentiels() {
        assertThat(Arrays.stream(Indication.values()).map(Indication::code)).containsExactly("total-passed", "total-failed", "indeterminate");
        assertThat(SousIndication.REVOKED_NO_POE.code()).isEqualTo("revoked-no-poe");
        assertThat(Arrays.stream(SousIndication.values()).map(SousIndication::code)).allMatch(c -> c.matches("[a-z-]+")).doesNotHaveDuplicates();
    }

    @Test
    void les_constats_refusent_une_revocation_sans_donnees_et_les_valeurs_absentes() {
        assertThatThrownBy(() -> new Statut(false, Optional.of(SIGNEE))).isInstanceOf(IllegalArgumentException.class);
        assertThat(Statut.bon().connu()).isTrue();
        assertThat(Statut.inconnu().connu()).isFalse();
        assertThatThrownBy(() -> new Statut(true, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Validite(null, FIN)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Validite(DEBUT, null)).isInstanceOf(NullPointerException.class);
        Validite v = new Validite(DEBUT, FIN);
        assertThatThrownBy(() -> new ConstatsSignature(true, true, true, true, null, Statut.bon(), Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ConstatsSignature(true, true, true, true, v, null, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ConstatsSignature(true, true, true, true, v, Statut.bon(), null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ResultatValidation(null, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ResultatValidation(Indication.TOTAL_PASSED, null)).isInstanceOf(NullPointerException.class);
    }
}
