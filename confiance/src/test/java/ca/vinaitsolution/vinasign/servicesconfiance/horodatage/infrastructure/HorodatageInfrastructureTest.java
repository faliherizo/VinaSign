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
        var suivi = new HorlogeNonSurveillee(Clock.fixed(t, ZoneOffset.UTC));
        assertThat(suivi.dernierReleve()).isEmpty();
        assertThat(suivi.horsToleranceDepuis()).isEmpty();
        assertThat(new HorodatageConfiguration().aucuneSource().sources()).as("sans chrony, aucune source").isEmpty();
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
                java.util.Map.of("courante", new HorodatageProprietes.Unite("tsa", Path.of("c.pem"), null)), java.time.Duration.ofDays(1), 4096);
        assertThat(p.toString()).isEqualTo("HorodatageProprietes[politique=1.2.3, unites=[courante]]");
    }

    @Test
    void les_unites_configurees_sont_lues_par_code_avec_leur_emplacement_declare_ou_le_libelle_par_defaut(@TempDir Path dossier)
            throws Exception {
        var certificats = new ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai();
        certificats.ecrireChaine("tsa.pem", certificats.serveur.certificat(), certificats.ac.certificat());
        Path chaine = certificats.fichier("tsa.pem");
        var p = new HorodatageProprietes("1.2.3", java.util.List.of("2.16.840.1.101.3.4.2.1"), java.time.Duration.ofSeconds(1),
                java.time.Duration.ofMillis(100), false, Path.of("m.cfg"), "pin",
                java.util.Map.of("z-suivante", new HorodatageProprietes.Unite("b", chaine, " "),
                        "courante", new HorodatageProprietes.Unite("a", chaine, "HSM salle B, partition 2")),
                java.time.Duration.ofHours(1), 4096);
        var unites = new UnitesConfigurees(p).unites();
        assertThat(unites).extracting(u -> u.periode().unite()).containsExactly("courante", "z-suivante");
        assertThat(unites.get(0).emplacementCle()).isEqualTo("HSM salle B, partition 2");
        assertThat(unites.get(1).emplacementCle()).isEqualTo(HorodatageProprietes.Unite.EMPLACEMENT_NON_DECLARE);
        var certificat = certificats.serveur.certificat();
        assertThat(unites.get(0).sujet()).isEqualTo(certificat.getSubjectX500Principal().getName());
        assertThat(unites.get(0).periode().debut()).isEqualTo(certificat.getNotBefore().toInstant());
        assertThat(unites.get(0).periode().finUsage()).isEqualTo(certificat.getNotBefore().toInstant().plusSeconds(3600));
        assertThat(unites.get(0).periode().finValidite()).isEqualTo(certificat.getNotAfter().toInstant());
    }
}
