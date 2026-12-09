package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.NumerosDeSerieAleatoires;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HorodatageInfrastructureTest {

    @Test
    void les_numeros_de_serie_sont_positifs_de_127_bits_et_distincts() {
        NumerosDeSerieAleatoires numeros = new NumerosDeSerieAleatoires(new SecureRandom());
        Set<BigInteger> vus = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            BigInteger n = numeros.suivant();
            assertThat(n.signum()).isPositive();
            assertThat(n.bitLength()).isEqualTo(127);
            vus.add(n);
        }
        assertThat(vus).hasSize(1000);
    }

    @Test
    void l_horloge_non_surveillee_ne_pretend_aucun_ecart() {
        Instant t = Instant.parse("2026-12-05T12:00:00Z");
        var mesure = new HorlogeNonSurveillee(Clock.fixed(t, ZoneOffset.UTC)).mesurer();
        assertThat(mesure.instant()).isEqualTo(t);
        assertThat(mesure.ecart()).isEmpty();
    }

    @Test
    void une_chaine_illisible_empeche_le_demarrage_sans_divulguer_le_chemin_complet(@TempDir Path dossier) throws Exception {
        Path pem = Files.writeString(dossier.resolve("tsa.pem"), "-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----\n");
        assertThatThrownBy(() -> ChainePem.lire(pem)).hasMessageContaining("tsa.pem").hasMessageNotContaining(dossier.toString());
        assertThatThrownBy(() -> ChainePem.lire(dossier.resolve("absent.pem"))).hasMessageContaining("absent.pem");
    }

    @Test
    void une_chaine_pem_se_lit_dans_l_ordre_du_fichier(@TempDir Path dossier) throws Exception {
        var certificats = new ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai();
        certificats.ecrireChaine("chaine.pem", certificats.serveur.certificat(), certificats.ac.certificat());
        assertThat(ChainePem.lire(certificats.fichier("chaine.pem")))
                .containsExactly(certificats.serveur.certificat(), certificats.ac.certificat());
    }

    @Test
    void les_proprietes_ne_divulguent_pas_le_pin() {
        var p = new HorodatageProprietes("1.2.3", java.util.List.of("2.16.840.1.101.3.4.2.1"), java.time.Duration.ofSeconds(1),
                java.time.Duration.ofMillis(100), false, Path.of("m.cfg"), "pin-secret",
                java.util.Map.of("courante", new HorodatageProprietes.Unite("tsa", Path.of("c.pem"))), java.time.Duration.ofDays(1), 4096);
        assertThat(p.toString()).isEqualTo("HorodatageProprietes[politique=1.2.3, unites=[courante]]");
    }
}
