package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;

class AutoriteProprietesTest {

    private static final AcEnLigne AC = new AcEnLigne("cle", Path.of("ac.pem"), "SHA-256", null);

    @Test
    void sans_ac_en_ligne_ni_profil_le_module_n_est_pas_requis() {
        var p = new AutoriteProprietes(null, null, null, null);
        assertThat(p.autorites()).isEmpty();
        assertThat(p.profils()).isEmpty();
    }

    @Test
    void une_ac_en_ligne_exige_le_module_et_le_pin() {
        var complet = new AutoriteProprietes(Path.of("m.cfg"), "pin", Map.of("ac", AC), Map.of());
        assertThat(complet.modulePkcs11()).isEqualTo(Path.of("m.cfg"));
        assertThat(complet.pin()).isEqualTo("pin");
        assertThatThrownBy(() -> new AutoriteProprietes(null, "pin", Map.of("ac", AC), Map.of()))
                .hasMessageContaining("module PKCS#11");
        assertThatThrownBy(() -> new AutoriteProprietes(Path.of("m.cfg"), null, Map.of("ac", AC), Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AutoriteProprietes(Path.of("m.cfg"), " ", Map.of("ac", AC), Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new AutoriteProprietes(Path.of("m.cfg"), "pin", Map.of("ac", AC), Map.of()).autorites()).containsKey("ac");
    }

    @Test
    void les_profils_declares_sont_conserves_et_copies() {
        var profils = new java.util.HashMap<String, ProfilConfigure>();
        profils.put("tsa", new ProfilConfigure(false, null, Set.of(UsageCle.SIGNATURE_NUMERIQUE), null, false, null,
                Duration.ofDays(1), false));
        var p = new AutoriteProprietes(null, null, null, profils);
        profils.clear();
        assertThat(p.profils()).containsOnlyKeys("tsa");
    }

    @Test
    void la_trace_ne_montre_jamais_le_pin() {
        var p = new AutoriteProprietes(Path.of("m.cfg"), "secret-1234", Map.of("ac", AC), Map.of());
        assertThat(p.toString()).contains("ac").doesNotContain("secret-1234");
    }

    @Test
    void un_profil_de_configuration_devient_un_profil_du_domaine() {
        var tsa = ProfilsDeConfiguration.versDomaine("tsa", new ProfilConfigure(false, null, Set.of(UsageCle.SIGNATURE_NUMERIQUE),
                List.of(ProfilCertificat.HORODATAGE), true, "1.2.3", Duration.ofDays(1), false));
        assertThat(tsa.code()).isEqualTo("tsa");
        assertThat(tsa.politique()).hasValue("1.2.3");
        assertThat(tsa.longueurChemin()).isEmpty();
        var racine = ProfilsDeConfiguration.versDomaine("racine", new ProfilConfigure(true, 1, Set.of(UsageCle.SIGNATURE_CERTIFICAT, UsageCle.SIGNATURE_CRL),
                null, false, " ", Duration.ofDays(1), false));
        assertThat(racine.longueurChemin()).hasValue(1);
        assertThat(racine.usagesEtendus()).isEmpty();
        assertThat(ProfilsDeConfiguration.versDomaine(Map.of("r", new ProfilConfigure(true, 1,
                Set.of(UsageCle.SIGNATURE_CERTIFICAT, UsageCle.SIGNATURE_CRL), null, false, null, Duration.ofDays(1), false))))
                .containsOnlyKeys("r");
        assertThat(racine.politique()).as("politique vide : absente (PEN non encore attribué)").isEmpty();
        assertThat(ProfilsDeConfiguration.versDomaine("ac", new ProfilConfigure(true, null, Set.of(UsageCle.SIGNATURE_CERTIFICAT, UsageCle.SIGNATURE_CRL),
                null, false, null, Duration.ofDays(1), false)).politique()).isEmpty();
    }
}
