package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Quand;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

public class EtapesExposition {

    private static final CertificatsDEssai C = ServiceEssai.CERTIFICATS;
    private static final Map<String, CertificatsDEssai.Identite> CLIENTS = Map.of(
            "autorisé", C.autorise, "non autorisé", C.nonAutorise, "étranger", C.etranger);

    @Autowired
    ConnecteurPublic connecteurPublic;

    @Value("${local.server.port}")
    int portInterne;

    private HttpResponse<String> reponse;
    private IOException refus;

    @Quand("le client {string} appelle {string} sur le connecteur interne")
    public void appelInterne(String client, String chemin) throws Exception {
        try {
            reponse = C.client(CLIENTS.get(client)).send(HttpRequest.newBuilder(URI.create("https://localhost:" + portInterne + chemin))
                    .build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            refus = e;
        }
    }

    @Quand("un visiteur appelle {string} sur le connecteur public")
    public void appelPublic(String chemin) throws Exception {
        reponse = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + connecteurPublic.port() + chemin)).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Alors("la réponse a le statut {int}")
    public void statut(int attendu) {
        assertThat(reponse.statusCode()).isEqualTo(attendu);
    }

    @Alors("la réponse contient {string}")
    public void contient(String texte) {
        assertThat(reponse.body()).contains(texte);
    }

    @Alors("la connexion est refusée")
    public void connexionRefusee() {
        assertThat(refus).as("poignée de main TLS refusée").isNotNull();
        assertThat(reponse).isNull();
    }
}
