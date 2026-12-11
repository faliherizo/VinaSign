package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** VS-161 et VS-164 : état d'émission, sources de temps et latences sur fenêtre glissante, sans horloge lue ici. */
class SupervisionHorodatageDomaineTest {

    private static final Instant T = Instant.parse("2026-12-05T12:00:00Z");
    private static final String SHA256 = "2.16.840.1.101.3.4.2.1";

    private static PolitiqueHorodatage politique(boolean laboratoire) {
        return new PolitiqueHorodatage("1.3.6.1.4.1.32473.1.2", Set.of(SHA256), Duration.ofSeconds(1), Duration.ofMillis(100),
                laboratoire);
    }

    private static Duration ms(long n) {
        return Duration.ofMillis(n);
    }

    @Test
    void la_tsa_emet_si_la_politique_accepte_l_horloge_refuse_si_un_releve_l_en_empeche_et_sinon_l_etat_est_inconnu() {
        MesureHorloge juste = new MesureHorloge(T, Optional.of(ms(10)));
        MesureHorloge hors = new MesureHorloge(T, Optional.of(ms(500)));
        MesureHorloge inconnue = new MesureHorloge(T, Optional.empty());
        assertThat(EtatEmission.de(politique(false), juste, true)).isEqualTo(EtatEmission.EMET);
        assertThat(EtatEmission.de(politique(false), hors, true)).isEqualTo(EtatEmission.REFUSE);
        assertThat(EtatEmission.de(politique(false), inconnue, false)).isEqualTo(EtatEmission.INCONNU);
        assertThat(EtatEmission.de(politique(true), inconnue, false)).isEqualTo(EtatEmission.EMET);
        assertThat(Arrays.stream(EtatEmission.values()).map(EtatEmission::code)).containsExactly("emet", "refuse", "inconnu");
    }

    @Test
    void une_source_affiche_son_protocole_et_garde_un_ecart_inconnu_distinct_de_zero() {
        SourceTemps nts = new SourceTemps("192.0.2.1", true, Optional.of(ms(2)), EtatSource.RETENUE);
        SourceTemps ntp = new SourceTemps("198.51.100.3", false, Optional.empty(), EtatSource.INJOIGNABLE);
        assertThat(nts.protocole()).isEqualTo("NTS");
        assertThat(ntp.protocole()).isEqualTo("NTP");
        assertThat(ntp.ecart()).isEmpty();
        assertThat(Arrays.stream(EtatSource.values()).map(EtatSource::code))
                .containsExactly("retenue", "candidate", "injoignable", "ecartee");
        assertThatNullPointerException().isThrownBy(() -> new SourceTemps(null, true, Optional.empty(), EtatSource.RETENUE));
        assertThatNullPointerException().isThrownBy(() -> new SourceTemps("a", true, null, EtatSource.RETENUE));
        assertThatNullPointerException().isThrownBy(() -> new SourceTemps("a", true, Optional.empty(), null));
    }

    @Test
    void sans_demande_la_fenetre_n_a_ni_volume_ni_p95() {
        FenetreLatences fenetre = new FenetreLatences(Duration.ofHours(1), 10);
        assertThat(fenetre.fenetre()).isEqualTo(Duration.ofHours(1));
        assertThat(fenetre.resume(T)).isEqualTo(new FenetreLatences.Resume(0, Optional.empty()));
        assertThatNullPointerException().isThrownBy(() -> new FenetreLatences.Resume(0, null));
    }

    @Test
    void le_p95_est_la_latence_au_rang_le_plus_proche() {
        FenetreLatences fenetre = new FenetreLatences(Duration.ofHours(1), 100);
        for (int i = 1; i <= 20; i++) {
            fenetre.enregistrer(T.minusSeconds(i), ms(i));
        }
        FenetreLatences.Resume resume = fenetre.resume(T);
        assertThat(resume.demandes()).isEqualTo(20);
        assertThat(resume.p95()).hasValue(ms(19));
    }

    @Test
    void une_demande_unique_est_son_propre_p95_et_une_latence_negative_compte_pour_zero() {
        FenetreLatences fenetre = new FenetreLatences(Duration.ofSeconds(10), 4);
        fenetre.enregistrer(T, ms(-5));
        assertThat(fenetre.resume(T)).isEqualTo(new FenetreLatences.Resume(1, Optional.of(Duration.ZERO)));
    }

    @Test
    void les_demandes_sorties_de_la_fenetre_ne_comptent_plus() {
        FenetreLatences fenetre = new FenetreLatences(Duration.ofSeconds(10), 10);
        fenetre.enregistrer(T, ms(90));
        fenetre.enregistrer(T.plusSeconds(5), ms(10));
        FenetreLatences.Resume aDix = fenetre.resume(T.plusSeconds(9));
        assertThat(aDix).isEqualTo(new FenetreLatences.Resume(2, Optional.of(ms(90))));
        FenetreLatences.Resume aOnze = fenetre.resume(T.plusSeconds(10));
        assertThat(aOnze).isEqualTo(new FenetreLatences.Resume(1, Optional.of(ms(10))));
        assertThat(fenetre.resume(T.plusSeconds(30))).isEqualTo(new FenetreLatences.Resume(0, Optional.empty()));
    }

    @Test
    void la_borne_du_p95_tient_compte_des_fractions_de_seconde() {
        FenetreLatences fenetre = new FenetreLatences(Duration.ofSeconds(1), 4);
        fenetre.enregistrer(T.plusMillis(600), ms(7));
        assertThat(fenetre.resume(T.plusMillis(1500)).p95()).as("finie 900 ms avant : dans la fenêtre d'une seconde").hasValue(ms(7));
        assertThat(fenetre.resume(T.plusMillis(1700)).p95()).as("finie 1,1 s avant : hors de la fenêtre").isEmpty();
    }

    @Test
    void une_demande_posterieure_a_l_instant_du_resume_n_est_pas_comptee() {
        FenetreLatences fenetre = new FenetreLatences(Duration.ofSeconds(10), 10);
        fenetre.enregistrer(T.plusSeconds(3), ms(10));
        assertThat(fenetre.resume(T).demandes()).isZero();
    }

    @Test
    void plusieurs_demandes_de_la_meme_seconde_s_additionnent_et_une_seconde_recyclee_repart_de_zero() {
        FenetreLatences fenetre = new FenetreLatences(Duration.ofSeconds(2), 10);
        fenetre.enregistrer(T, ms(1));
        fenetre.enregistrer(T, ms(2));
        assertThat(fenetre.resume(T).demandes()).isEqualTo(2);
        fenetre.enregistrer(T.plusSeconds(2), ms(3));
        assertThat(fenetre.resume(T.plusSeconds(2)).demandes()).isEqualTo(1);
    }

    @Test
    void au_dela_de_la_capacite_le_p95_ne_porte_que_sur_les_plus_recentes_mais_le_volume_reste_exact() {
        FenetreLatences fenetre = new FenetreLatences(Duration.ofHours(1), 2);
        fenetre.enregistrer(T, ms(1000));
        fenetre.enregistrer(T, ms(1));
        fenetre.enregistrer(T, ms(2));
        FenetreLatences.Resume resume = fenetre.resume(T);
        assertThat(resume.demandes()).isEqualTo(3);
        assertThat(resume.p95()).hasValue(ms(2));
    }

    @Test
    void la_fenetre_va_d_une_seconde_a_un_jour_et_garde_au_moins_une_latence() {
        assertThat(new FenetreLatences(Duration.ofSeconds(1), 1).fenetre()).isEqualTo(Duration.ofSeconds(1));
        assertThat(new FenetreLatences(Duration.ofDays(1), 1).fenetre()).isEqualTo(Duration.ofDays(1));
        assertThatThrownBy(() -> new FenetreLatences(Duration.ofMillis(999), 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FenetreLatences(Duration.ofDays(1).plusSeconds(1), 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FenetreLatences(Duration.ofHours(1), 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatNullPointerException().isThrownBy(() -> new FenetreLatences(null, 1));
    }
}
