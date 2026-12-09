package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;

/** Hors Spring : le connecteur public s'ajoute à Tomcat, sur le port configuré, à côté du connecteur mTLS. */
class ConnecteurPublicTest {

    @Test
    void le_connecteur_public_est_ajoute_a_tomcat_sur_le_port_configure() {
        TomcatServletWebServerFactory tomcat = new TomcatServletWebServerFactory();
        new ConnecteurPublic(new ConfigurationExposition(8081, List.of("plateforme"))).customize(tomcat);
        assertThat(tomcat.getAdditionalTomcatConnectors()).singleElement()
                .satisfies(c -> assertThat(c.getPort()).isEqualTo(8081));
    }

    @Test
    void le_connecteur_public_decode_la_barre_oblique_codee_d_ocsp_par_get() {
        TomcatServletWebServerFactory tomcat = new TomcatServletWebServerFactory();
        new ConnecteurPublic(new ConfigurationExposition(8081, List.of("plateforme"))).customize(tomcat);
        assertThat(tomcat.getAdditionalTomcatConnectors().get(0).getEncodedSolidusHandling())
                .isEqualTo(org.apache.tomcat.util.buf.EncodedSolidusHandling.DECODE.getValue());
    }
}
