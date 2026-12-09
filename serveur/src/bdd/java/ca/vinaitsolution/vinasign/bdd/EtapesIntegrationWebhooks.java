package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.integration.application.LivrerWebhooks;
import ca.vinaitsolution.vinasign.integration.application.SignatureWebhook;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest.Application;
import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Webhooks livrés à un vrai récepteur HTTP local, seule destination admise malgré la garde anti-SSRF ; le récepteur
 * répond le code choisi par le scénario. Les noms d'événement viennent du référentiel des événements d'enveloppe.
 */
public class EtapesIntegrationWebhooks {

    /** Requête reçue par le récepteur. */
    record Recue(Map<String, String> entetes, byte[] corps) {

        String texte() {
            return new String(corps, StandardCharsets.UTF_8);
        }
    }

    static final List<Recue> RECUES = new CopyOnWriteArrayList<>();
    static final AtomicInteger REPONSE = new AtomicInteger(200);

    /** Récepteur local des webhooks, déclaré destination admise. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Recepteur {

        static final HttpServer SERVEUR = demarrer();

        private static HttpServer demarrer() {
            try {
                HttpServer s = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
                s.createContext("/recepteur", e -> {
                    RECUES.add(new Recue(Map.of("signature", String.valueOf(e.getRequestHeaders().getFirst("VinaSign-Signature")),
                            "evenement", String.valueOf(e.getRequestHeaders().getFirst("VinaSign-Event-Id")),
                            "type", String.valueOf(e.getRequestHeaders().getFirst("VinaSign-Event-Type"))), e.getRequestBody().readAllBytes()));
                    e.sendResponseHeaders(REPONSE.get(), -1);
                    e.close();
                });
                s.start();
                return s;
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        static String url() {
            return "http://localhost:" + SERVEUR.getAddress().getPort() + "/recepteur";
        }

        @Bean
        DynamicPropertyRegistrar bddDestinationWebhookAdmise() {
            return r -> r.add("vinasign.webhooks.autorises", () -> "localhost:" + SERVEUR.getAddress().getPort());
        }
    }

    @Autowired
    Api api;

    @Autowired
    com.fasterxml.jackson.databind.ObjectMapper json;

    @Autowired
    org.springframework.test.web.servlet.MockMvc mvc;

    @Autowired
    EtapesSession session;

    @Autowired
    LivrerWebhooks livraison;

    private String secret;
    private String destination;
    private int recuesAvant;

    private String webhook(String evenement) throws Exception {
        return session.valeurs("evenement-enveloppe").stream().filter(v -> v.get("code").asText().equals(evenement)).findFirst()
                .orElseThrow().path("attributs").path("webhook").asText();
    }

    private MockHttpServletResponse declarer(Object corps) throws Exception {
        MockHttpServletResponse r = session.appel(post("/api/v1/webhooks"), corps);
        if (r.getStatus() == 201) {
            secret = api.corps().get("secret").asText();
            destination = api.corps().get("id").asText();
        }
        return r;
    }

    @Quand("l'application d'envoi déclare son récepteur de webhooks pour l'événement {string}")
    public void declareEvenement(String evenement) throws Exception {
        RECUES.clear();
        REPONSE.set(200);
        declarer(Map.of("url", Recepteur.url(), "evenements", List.of(webhook(evenement))));
    }

    @Etantdonné("l'application d'envoi a déclaré son récepteur de webhooks")
    public void declare() throws Exception {
        RECUES.clear();
        REPONSE.set(200);
        assertThat(declarer(Map.of("url", Recepteur.url())).getStatus()).isEqualTo(201);
    }

    @Etantdonné("le récepteur de webhooks répond {int}")
    public void repond(int statut) {
        REPONSE.set(statut);
    }

    @Quand("l'application d'envoi déclare un webhook vers {string}")
    public void declareVers(String url) throws Exception {
        declarer(Map.of("url", url));
    }

    @Quand("l'application d'envoi déclare son récepteur de webhooks pour un événement absent du référentiel")
    public void declareEvenementInconnu() throws Exception {
        declarer(Map.of("url", Recepteur.url(), "evenements", List.of("evenement.inconnu")));
    }

    @Alors("le secret de signature est remis une seule fois et conservé chiffré")
    public void secretUneFois() throws Exception {
        assertThat(secret.length()).as("256 bits").isGreaterThanOrEqualTo(43);
        session.appel(get("/api/v1/webhooks"), null);
        assertThat(api.reponse().getContentAsString()).doesNotContain(secret);
        assertThat(session.base().queryForObject("SELECT secret_chiffre FROM webhook_destination WHERE id = ?::uuid", String.class, destination))
                .doesNotContain(secret);
    }

    @Quand("la tâche de livraison des webhooks passe")
    public void livrer() {
        recuesAvant = RECUES.size();
        livraison.executer();
    }

    private Recue recuePourEnveloppe() {
        return RECUES.stream().filter(x -> x.texte().contains(session.enveloppe())).findFirst().orElseThrow(
                () -> new AssertionError("aucun webhook reçu pour l'enveloppe"));
    }

    @Alors("le récepteur reçoit l'événement {string} de l'enveloppe, signé et horodaté")
    public void recu(String evenement) throws Exception {
        Recue r = recuePourEnveloppe();
        assertThat(r.entetes().get("type")).isEqualTo(webhook(evenement));
        assertThat(SignatureWebhook.verifier(secret.getBytes(StandardCharsets.UTF_8), r.entetes().get("signature"), r.corps(),
                Instant.now().getEpochSecond(), 300)).isTrue();
        assertThat(json.readTree(r.corps()).get("id").asText()).as("identifiant de déduplication").isEqualTo(r.entetes().get("evenement"));
    }

    @Alors("le webhook ne porte aucun renseignement personnel du signataire {string}")
    public void sansRenseignementPersonnel(String nom) {
        assertThat(recuePourEnveloppe().texte()).doesNotContain(session.courriel(nom)).doesNotContain(nom);
    }

    private JsonNode livraisons() throws Exception {
        MockHttpServletResponse r = session.appel(get("/api/v1/webhooks/" + destination + "/deliveries"), null);
        assertThat(r.getStatus()).isEqualTo(200);
        return api.corps();
    }

    @Alors("la livraison est tracée comme acceptée par le récepteur")
    public void traceeAcceptee() throws Exception {
        JsonNode l = livraisons().get(0);
        assertThat(l.get("dernierCode").asInt()).isEqualTo(200);
        assertThat(l.hasNonNull("livreLe")).isTrue();
    }

    @Alors("la livraison est tracée en échec, avec une reprise prévue plus tard")
    public void traceeEchec() throws Exception {
        JsonNode l = livraisons().get(0);
        assertThat(l.get("dernierCode").asInt()).isEqualTo(REPONSE.get());
        assertThat(l.get("tentatives").asInt()).isEqualTo(1);
        assertThat(Instant.parse(l.get("prochaineTentative").asText())).isAfter(Instant.now());
        assertThat(l.hasNonNull("livreLe")).isFalse();
    }

    @Alors("rien n'est renvoyé avant l'échéance de reprise")
    public void rienAvantEcheance() {
        livraison.executer();
        assertThat(RECUES).hasSize(recuesAvant + 1);
    }

    @Quand("l'application d'envoi retire sa destination de webhooks")
    public void retirer() throws Exception {
        session.appel(delete("/api/v1/webhooks/" + destination), null);
    }

    @Alors("l'application d'envoi ne liste plus aucune destination de webhooks")
    public void plusAucune() throws Exception {
        session.appel(get("/api/v1/webhooks"), null);
        assertThat(api.corps()).isEmpty();
    }

    @Quand("une autre application consulte les livraisons de cette destination")
    public void autreApplication() throws Exception {
        Application autre = session.nouvelleApplication("Autre organisation");
        api.executer(get("/api/v1/webhooks/" + destination + "/deliveries").with(session.jetonApplication(autre, session.portees())));
    }

    @Quand("l'application d'envoi, sans la portée {string}, liste ses webhooks")
    public void sansPortee(String portee) throws Exception {
        String retiree = session.code("portee-api", portee);
        List<String> reduites = session.portees().stream().filter(p -> !p.equals(retiree)).toList();
        api.executer(get("/api/v1/webhooks").with(session.jetonApplication(session.application(), reduites)));
    }
}
