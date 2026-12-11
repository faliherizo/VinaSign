package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.chrony;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.ChronyDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ReleveurSynchronisation.ReleveImpossible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.EtatSource;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.SourceTemps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChronyTest {

    private static final Instant T = Instant.parse("2026-12-06T12:00:00Z");
    private static final Clock HORLOGE = Clock.fixed(T, ZoneOffset.UTC);

    @Test
    void le_suivi_donne_l_etat_le_decalage_le_delai_et_la_dispersion() {
        var suivi = SortieChronyc.suivi(ChronyDEssai.tracking("-0.000002000", "0.004000000", "0.000500000", "Normal"));
        assertThat(suivi.synchronisee()).isTrue();
        assertThat(suivi.decalage()).isEqualTo(Duration.ofNanos(-2000));
        assertThat(suivi.delaiRacine()).isEqualTo(Duration.ofMillis(4));
        assertThat(suivi.dispersionRacine()).isEqualTo(Duration.ofNanos(500_000));
        assertThat(SortieChronyc.suivi(ChronyDEssai.tracking("0", "-0.001", "-0.002", "Not synchronised")))
                .isEqualTo(new SortieChronyc.Suivi(false, Duration.ZERO, Duration.ofMillis(1), Duration.ofMillis(2)));
        assertThat(SortieChronyc.suivi("\n" + ChronyDEssai.tracking("0", "0", "0", "Normal") + "  \n").synchronisee()).isTrue();
    }

    @Test
    void une_sortie_de_suivi_inattendue_rend_le_releve_impossible() {
        String ligne = ChronyDEssai.tracking("0", "0", "0", "Normal");
        assertThatThrownBy(() -> SortieChronyc.suivi("")).isInstanceOf(ReleveImpossible.class);
        assertThatThrownBy(() -> SortieChronyc.suivi(ligne + ligne)).isInstanceOf(ReleveImpossible.class);
        assertThatThrownBy(() -> SortieChronyc.suivi("a,b,c\n")).isInstanceOf(ReleveImpossible.class);
        assertThatThrownBy(() -> SortieChronyc.suivi(ChronyDEssai.tracking("abc", "0", "0", "Normal")))
                .isInstanceOf(ReleveImpossible.class).hasCauseInstanceOf(NumberFormatException.class);
        assertThatThrownBy(() -> SortieChronyc.suivi(ChronyDEssai.tracking("1e30", "0", "0", "Normal")))
                .isInstanceOf(ReleveImpossible.class).hasCauseInstanceOf(ArithmeticException.class);
    }

    @Test
    void les_durees_sont_arrondies_vers_le_haut_a_la_nanoseconde() {
        assertThat(SortieChronyc.secondes("0.0000000001")).isEqualTo(Duration.ofNanos(1));
        assertThat(SortieChronyc.secondes("-0.0000000001")).isEqualTo(Duration.ofNanos(-1));
    }

    @Test
    void seules_comptent_les_sources_retenues_authentifiees_par_nts() {
        String sources = "^,*,192.0.2.1,1,6,377,12,0,0,0\n^,+,192.0.2.2,1,6,377,12,0,0,0\n^,-,192.0.2.3,1,6,377,12,0,0,0\n"
                + "^,+,192.0.2.4,1,6,377,12,0,0,0\n\n^,*\n";
        String authdata = "192.0.2.1,NTS,1\n192.0.2.2,NTS,1\n192.0.2.3,NTS,1\n192.0.2.4,SK,1\n192.0.2.5\n";
        assertThat(SortieChronyc.sourcesAuthentifiees(sources, authdata)).isEqualTo(2);
    }

    @Test
    void le_releveur_lit_chronyc_et_date_son_releve() {
        var releve = new ReleveurChronyc(ChronyDEssai.synchronisee(3, "0.000500000").chronyc, Duration.ofSeconds(5), HORLOGE).relever();
        assertThat(releve.le()).isEqualTo(T);
        assertThat(releve.synchronisee()).isTrue();
        assertThat(releve.sourcesAuthentifiees()).isEqualTo(3);
        assertThat(releve.decalage()).isEqualTo(Duration.ofNanos(-2000));
        assertThat(releve.dispersionRacine()).isEqualTo(Duration.ofNanos(500_000));
        assertThat(releve.delaiRacine()).isZero();
        assertThat(releve.borneErreur()).isEqualTo(Duration.ofNanos(502_000));
    }

    @Test
    void un_chronyc_en_echec_absent_ou_muet_rend_le_releve_impossible(@TempDir Path dossier) throws Exception {
        ChronyDEssai muet = ChronyDEssai.synchronisee(3, "0");
        muet.muet();
        assertThatThrownBy(() -> new ReleveurChronyc(muet.chronyc, Duration.ofSeconds(5), HORLOGE).relever())
                .isInstanceOf(ReleveImpossible.class).hasMessageContaining("code de sortie 1");
        assertThatThrownBy(() -> new ReleveurChronyc(dossier.resolve("absent"), Duration.ofSeconds(5), HORLOGE).relever())
                .isInstanceOf(ReleveImpossible.class).hasMessageContaining("lancement impossible");
        Path lent = dossier.resolve("lent");
        Files.writeString(lent, "#!/bin/sh\nsleep 5\n");
        lent.toFile().setExecutable(true);
        long debut = System.nanoTime();
        assertThatThrownBy(() -> new ReleveurChronyc(lent, Duration.ofMillis(200), HORLOGE).relever())
                .isInstanceOf(ReleveImpossible.class).hasMessageContaining("aucune réponse");
        assertThat(Duration.ofNanos(System.nanoTime() - debut)).isLessThan(Duration.ofSeconds(4));
    }

    @Test
    void un_releve_interrompu_rend_la_main_en_preservant_l_interruption() {
        var releveur = new ReleveurChronyc(ChronyDEssai.synchronisee(3, "0").chronyc, Duration.ofSeconds(5), HORLOGE);
        Thread.currentThread().interrupt();
        try {
            assertThatThrownBy(releveur::relever).isInstanceOf(ReleveImpossible.class).hasMessageContaining("interrompu");
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void chaque_source_porte_son_protocole_son_ecart_ajuste_et_son_sort_dans_la_selection() {
        String sources = "^,*,192.0.2.1,1,6,377,12,-0.000012,0,0\n^,+,192.0.2.2,1,6,377,12,0.000003,0,0\n"
                + "^,-,192.0.2.3,1,6,377,12,0.001,0,0\n^,?,192.0.2.4,1,6,0,12,0.5,0,0\n^,x,192.0.2.5,1,6,377,12,0.2,0,0\n"
                + "^,~,192.0.2.6,1,6,377,12,0.3,0,0\n^,!,192.0.2.7,1,6,377,12,0.4,0,0\n";
        String authdata = "192.0.2.1,NTS,1\n192.0.2.3,NTS,1\n192.0.2.4,-,0\n";
        var lues = SortieChronyc.sources(sources, authdata);
        assertThat(lues).containsExactly(
                new SourceTemps("192.0.2.1", true, Optional.of(Duration.ofNanos(-12_000)), EtatSource.RETENUE),
                new SourceTemps("192.0.2.2", false, Optional.of(Duration.ofNanos(3_000)), EtatSource.RETENUE),
                new SourceTemps("192.0.2.3", true, Optional.of(Duration.ofMillis(1)), EtatSource.CANDIDATE),
                new SourceTemps("192.0.2.4", false, Optional.empty(), EtatSource.INJOIGNABLE),
                new SourceTemps("192.0.2.5", false, Optional.of(Duration.ofMillis(200)), EtatSource.ECARTEE),
                new SourceTemps("192.0.2.6", false, Optional.of(Duration.ofMillis(300)), EtatSource.ECARTEE),
                new SourceTemps("192.0.2.7", false, Optional.of(Duration.ofMillis(400)), EtatSource.ECARTEE));
        assertThat(SortieChronyc.sources("", "")).isEmpty();
    }

    @Test
    void une_ligne_de_source_tronquee_rend_le_detail_illisible_plutot_que_faux() {
        assertThatThrownBy(() -> SortieChronyc.sources("^,*,192.0.2.1\n", "")).isInstanceOf(ReleveImpossible.class)
                .hasMessageContaining("chronyc sources");
    }

    @Test
    void le_releveur_detaille_les_sources_du_chrony_d_essai() {
        var sources = new ReleveurChronyc(ChronyDEssai.synchronisee(2, "0").chronyc, Duration.ofSeconds(5), HORLOGE).sources();
        assertThat(sources).extracting(SourceTemps::nom).containsExactly("192.0.2.1", "192.0.2.2", "198.51.100.1", "198.51.100.2");
        assertThat(sources).extracting(SourceTemps::protocole).containsExactly("NTS", "NTS", "NTP", "NTS");
        assertThat(sources).extracting(SourceTemps::etat)
                .containsExactly(EtatSource.RETENUE, EtatSource.RETENUE, EtatSource.RETENUE, EtatSource.CANDIDATE);
    }
}
