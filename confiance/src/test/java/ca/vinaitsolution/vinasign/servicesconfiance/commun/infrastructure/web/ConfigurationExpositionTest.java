package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Refus par défaut dès le démarrage : sans client autorisé, ou avec un port hors limites, le service ne démarre pas. */
class ConfigurationExpositionTest {

    @EnableConfigurationProperties(ConfigurationExposition.class)
    static class Contexte {}

    private final ApplicationContextRunner contexte = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Contexte.class);

    @Test
    void une_configuration_complete_est_acceptee_et_figee() {
        contexte.withPropertyValues("vinasign.confiance.exposition.port-public=8080",
                        "vinasign.confiance.exposition.clients-autorises=plateforme,console")
                .run(c -> {
                    ConfigurationExposition configuration = c.getBean(ConfigurationExposition.class);
                    assertThat(configuration.clientsAutorises()).containsExactly("plateforme", "console");
                    assertThat(configuration.portPublic()).isEqualTo(8080);
                });
    }

    @Test
    void sans_client_autorise_le_demarrage_echoue() {
        contexte.withPropertyValues("vinasign.confiance.exposition.port-public=8080")
                .run(c -> assertThat(c).hasFailed());
    }

    @Test
    void un_port_hors_limites_ou_absent_fait_echouer_le_demarrage() {
        contexte.withPropertyValues("vinasign.confiance.exposition.port-public=70000",
                        "vinasign.confiance.exposition.clients-autorises=plateforme")
                .run(c -> assertThat(c).hasFailed());
        contexte.withPropertyValues("vinasign.confiance.exposition.clients-autorises=plateforme")
                .run(c -> assertThat(c).hasFailed());
    }

    @Test
    void un_nom_de_client_vide_est_refuse() {
        contexte.withPropertyValues("vinasign.confiance.exposition.port-public=8080",
                        "vinasign.confiance.exposition.clients-autorises[0]= ")
                .run(c -> assertThat(c).hasFailed());
    }
}
