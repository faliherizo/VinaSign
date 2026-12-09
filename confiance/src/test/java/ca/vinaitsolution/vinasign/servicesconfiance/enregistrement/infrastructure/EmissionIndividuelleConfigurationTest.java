package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.AutoriteProprietes;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.ProfilConfigure;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** VS-173 — le cas d'usage n'est construit que si chaque profil ouvert à l'émission individuelle est éphémère. */
class EmissionIndividuelleConfigurationTest {

    private static AutoriteProprietes autorite(Duration validite) {
        return new AutoriteProprietes(null, null, null, Map.of("certificat-individuel",
                new ProfilConfigure(false, null, Set.of(UsageCle.SIGNATURE_NUMERIQUE), List.of(), false, null, validite, false)));
    }

    private static EmissionIndividuelleProprietes ouvert() {
        return new EmissionIndividuelleProprietes(Map.of("signatures", Set.of("certificat-individuel")), Set.of("eleve"),
                Duration.ofMinutes(15), Duration.ofHours(1));
    }

    @Test
    void un_profil_ephemere_donne_le_cas_d_usage() {
        assertThat(new EmissionIndividuelleConfiguration().emettreCertificatIndividuel(ouvert(), autorite(Duration.ofHours(1)), null, null,
                Clock.systemUTC())).isNotNull();
    }

    @Test
    void un_profil_trop_long_empeche_le_demarrage() {
        assertThatThrownBy(() -> new EmissionIndividuelleConfiguration().emettreCertificatIndividuel(ouvert(), autorite(Duration.ofDays(1)), null,
                null, Clock.systemUTC())).isInstanceOf(IllegalStateException.class).hasMessageContaining("certificat-individuel");
    }
}
