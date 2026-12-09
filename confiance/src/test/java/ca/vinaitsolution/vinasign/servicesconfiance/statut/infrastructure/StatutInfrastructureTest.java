package ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.ConsulterCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EtatCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Statut;

class StatutInfrastructureTest {

    private static final Instant T0 = Instant.parse("2027-01-01T00:00:00Z");
    private static final RepondeurConfigure REPONDEUR = new RepondeurConfigure("cle", Path.of("ocsp.pem"));

    @Test
    void le_statut_suit_le_registre_et_un_numero_absent_est_inconnu() {
        var registre = new ConsulterCertificat((autorite, numero) -> switch (numero.intValue()) {
            case 1 -> Optional.of(new EtatCertificat(T0, T0.plusSeconds(60), Optional.empty()));
            case 2 -> Optional.of(new EtatCertificat(T0, T0.plusSeconds(60), Optional.of(new EtatCertificat.Revocation(T0, 4))));
            default -> Optional.empty();
        });
        var statuts = new StatutsParRegistre(registre);
        assertThat(statuts.statut("signatures", BigInteger.ONE)).isEqualTo(new Statut.Bon());
        assertThat(statuts.statut("signatures", BigInteger.TWO)).isEqualTo(new Statut.Revoque(T0, 4));
        assertThat(statuts.statut("signatures", BigInteger.TEN)).isEqualTo(new Statut.Inconnu());
    }

    @Test
    void un_numero_nul_ou_negatif_n_est_jamais_cherche_au_registre() {
        var registre = new ConsulterCertificat((autorite, numero) -> {
            throw new AssertionError("registre lu pour " + numero);
        });
        assertThat(registre.etat("signatures", BigInteger.ZERO)).isEmpty();
        assertThat(registre.etat("signatures", BigInteger.ONE.negate())).isEmpty();
    }

    @Test
    void un_delegue_exige_le_module_et_le_pin_et_la_demande_est_bornee() {
        assertThatThrownBy(() -> new StatutProprietes(Duration.ofHours(1), 1, 4096, null, "pin", Map.of("ac", REPONDEUR)))
                .hasMessageContaining("module PKCS#11");
        assertThatThrownBy(() -> new StatutProprietes(Duration.ofHours(1), 1, 4096, Path.of("m"), null, Map.of("ac", REPONDEUR)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StatutProprietes(Duration.ofHours(1), 1, 4096, Path.of("m"), " ", Map.of("ac", REPONDEUR)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StatutProprietes(Duration.ofHours(1), 1, 0, null, null, null))
                .hasMessageContaining("65 536");
        assertThatThrownBy(() -> new StatutProprietes(Duration.ofHours(1), 1, 65537, null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new StatutProprietes(Duration.ofHours(1), 1, 65536, null, null, null).repondeurs()).isEmpty();
        assertThat(new StatutProprietes(Duration.ofHours(1), 1, 1, null, null, null).tailleMaximaleDemande()).isOne();
    }

    @Test
    void les_proprietes_sont_rendues_telles_que_declarees_sans_jamais_montrer_le_pin() {
        var p = new StatutProprietes(Duration.ofHours(2), 7, 2048, Path.of("m.cfg"), "secret-9876", Map.of("signatures", REPONDEUR));
        assertThat(p.validite()).isEqualTo(Duration.ofHours(2));
        assertThat(p.interrogationsMaximales()).isEqualTo(7);
        assertThat(p.modulePkcs11()).isEqualTo(Path.of("m.cfg"));
        assertThat(p.pin()).isEqualTo("secret-9876");
        assertThat(p.repondeurs()).containsOnlyKeys("signatures");
        assertThat(p.toString()).contains("signatures").contains("PT2H").doesNotContain("secret-9876");
    }

    @Test
    void la_chaine_d_un_delegue_porte_son_certificat_puis_celui_de_l_ac() throws Exception {
        CertificatsDEssai essai = new CertificatsDEssai();
        essai.ecrireChaine("seul.pem", essai.ac.certificat());
        var p = new StatutProprietes(Duration.ofHours(1), 1, 4096, Path.of("m.cfg"), "pin",
                Map.of("ac", new RepondeurConfigure("cle", essai.fichier("seul.pem"))));
        assertThatThrownBy(() -> StatutConfiguration.repondeur(p, p.repondeurs().get("ac")))
                .hasMessageContaining("son certificat, puis celui de l'AC");
    }
}
