package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** VS-173 — attestation d'identité et politique d'émission individuelle sans opérateur (VS-ADR-012). */
class EmissionIndividuelleDomaineTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-06T12:00:00Z");
    private static final Duration FRAICHEUR = Duration.ofMinutes(15);
    private static final PolitiqueIndividuelle POLITIQUE = new PolitiqueIndividuelle(Map.of("signatures", Set.of("certificat-individuel")),
            Set.of("substantiel", "eleve"), FRAICHEUR);
    private static final ObjetDemande OBJET = new ObjetDemande("signatures", "certificat-individuel", "CN=Personne Essai", new byte[] {1});

    private static AttestationIdentite attestation(String assurance, Instant le) {
        return new AttestationIdentite("fournisseur-essai", "document-et-selfie", assurance, "verif_01:AB-9.z", le);
    }

    @Test
    void une_attestation_fraiche_d_un_niveau_accepte_rend_l_objet_admissible() {
        assertThat(POLITIQUE.exigerAdmissible(OBJET, attestation("substantiel", MAINTENANT.minusSeconds(60)), MAINTENANT)).isSameAs(OBJET);
        assertThat(POLITIQUE.exigerAdmissible(OBJET, attestation("eleve", MAINTENANT), MAINTENANT)).isSameAs(OBJET);
    }

    @Test
    void la_fraicheur_est_une_borne_incluse_et_le_futur_est_refuse() {
        assertThat(POLITIQUE.exigerAdmissible(OBJET, attestation("eleve", MAINTENANT.minus(FRAICHEUR)), MAINTENANT)).isSameAs(OBJET);
        assertThatThrownBy(() -> POLITIQUE.exigerAdmissible(OBJET, attestation("eleve", MAINTENANT.minus(FRAICHEUR).minusNanos(1)), MAINTENANT))
                .isInstanceOf(AttestationIrrecevable.class).hasMessageContaining("trop ancienne");
        assertThatThrownBy(() -> POLITIQUE.exigerAdmissible(OBJET, attestation("eleve", MAINTENANT.plusNanos(1)), MAINTENANT))
                .isInstanceOf(AttestationIrrecevable.class).hasMessageContaining("futur");
    }

    @Test
    void un_niveau_d_assurance_non_accepte_est_refuse() {
        assertThatThrownBy(() -> POLITIQUE.exigerAdmissible(OBJET, attestation("faible", MAINTENANT), MAINTENANT))
                .isInstanceOf(AttestationIrrecevable.class).isInstanceOf(EnregistrementRefuse.class).hasMessageContaining("« faible »");
    }

    @Test
    void seul_un_profil_ouvert_a_l_emission_individuelle_pour_cette_ac_est_admissible() {
        AttestationIdentite bonne = attestation("eleve", MAINTENANT);
        assertThatThrownBy(() -> POLITIQUE.exigerAdmissible(new ObjetDemande("signatures", "cachet-organisation", "CN=X", new byte[] {1}), bonne, MAINTENANT))
                .isInstanceOf(ObjetInadmissible.class);
        assertThatThrownBy(() -> POLITIQUE.exigerAdmissible(new ObjetDemande("infrastructure", "certificat-individuel", "CN=X", new byte[] {1}), bonne, MAINTENANT))
                .isInstanceOf(ObjetInadmissible.class);
    }

    @Test
    void la_politique_est_figee_et_exige_une_fraicheur_strictement_positive() {
        Map<String, Set<String>> profils = new HashMap<>(Map.of("signatures", Set.of("certificat-individuel")));
        Set<String> niveaux = new HashSet<>(Set.of("eleve"));
        PolitiqueIndividuelle p = new PolitiqueIndividuelle(profils, niveaux, Duration.ofNanos(1));
        profils.clear();
        niveaux.clear();
        assertThat(p.admissibles()).containsKey("signatures");
        assertThat(p.assurances()).containsExactly("eleve");
        assertThatThrownBy(() -> new PolitiqueIndividuelle(Map.of(), Set.of(), Duration.ZERO)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PolitiqueIndividuelle(Map.of(), Set.of(), Duration.ofSeconds(-1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PolitiqueIndividuelle(Map.of(), Set.of(), null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void l_attestation_n_admet_que_des_codes_et_une_reference_opaque() {
        assertThat(attestation("eleve", MAINTENANT).reference()).isEqualTo("verif_01:AB-9.z");
        String[][] invalides = {
                {null, "m", "a", "r"}, {"Majuscule", "m", "a", "r"}, {"f", "-tiret", "a", "r"}, {"f", "m", "a b", "r"},
                {"f", "m", "a", null}, {"f", "m", "a", "_debut"}, {"f", "m", "a", "r".repeat(129)}, {"f".repeat(65), "m", "a", "r"},
                {"f", null, "a", "r"}, {"f", "m", null, "r"}};
        for (String[] v : invalides) {
            assertThatThrownBy(() -> new AttestationIdentite(v[0], v[1], v[2], v[3], MAINTENANT)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(new AttestationIdentite("f".repeat(64), "m", "a", "r".repeat(128), MAINTENANT).fournisseur()).hasSize(64);
        assertThatThrownBy(() -> new AttestationIdentite("f", "m", "a", "r", null)).isInstanceOf(NullPointerException.class);
    }
}
