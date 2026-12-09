package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;

import org.apache.catalina.connector.Connector;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.stereotype.Component;

/**
 * Second connecteur Tomcat, en HTTP, pour les routes publiques (jetons RFC 3161, OCSP, CRL, certificats d'AC). Le
 * connecteur principal (server.port) reste en TLS avec certificat client exigé. Une requête est reconnue publique par le
 * port local qui l'a reçue, jamais par un en-tête que le client pourrait forger.
 */
@Component
public class ConnecteurPublic implements WebServerFactoryCustomizer<TomcatServletWebServerFactory> {

    private final Connector connecteur;

    public ConnecteurPublic(ConfigurationExposition configuration) {
        this.connecteur = new Connector(TomcatServletWebServerFactory.DEFAULT_PROTOCOL);
        this.connecteur.setPort(configuration.portPublic());
        // OCSP par GET (RFC 6960 annexe A) : le base64 de la demande contient « / », codé %2F dans le chemin. Décodé sur ce
        // seul connecteur, dont les routes sont limitées aux @RoutePublique ; le connecteur mTLS garde le refus par défaut.
        this.connecteur.setEncodedSolidusHandling(org.apache.tomcat.util.buf.EncodedSolidusHandling.DECODE.getValue());
    }

    @Override
    public void customize(TomcatServletWebServerFactory fabrique) {
        fabrique.addAdditionalTomcatConnectors(connecteur);
    }

    /** Port effectivement ouvert (utile quand la configuration demande 0). */
    public int port() {
        return connecteur.getLocalPort();
    }

    public boolean recoit(HttpServletRequest requete) {
        return requete.getLocalPort() == port();
    }
}
