package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ca.vinaitsolution.vinasign.chiffrement.infrastructure.JetonCoffre;
import ca.vinaitsolution.vinasign.enveloppe.infrastructure.stockage.StockageBrut;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.cucumber.java.Before;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Clé de données apportée par l'organisation (VS-133). Le coffre Azure de l'organisation est un serveur d'essai qui
 * répond comme l'API REST de Key Vault (wrapkey, unwrapkey) : chaque clé nommée y a son secret, et peut y être révoquée.
 */
public class EtapesCleDonnees {

    /** Coffre d'essai, et jeton de la plateforme qu'il exige (l'activation est dans {@link ContexteBdd}). */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Coffre {

        static final String JETON = "jeton-essai-" + UUID.randomUUID();
        static final Map<String, byte[]> CLES = new ConcurrentHashMap<>();
        static final Set<String> REVOQUEES = ConcurrentHashMap.newKeySet();
        static final HttpServer SERVEUR;
        private static final Pattern VALEUR = Pattern.compile("\"value\"\\s*:\\s*\"([A-Za-z0-9_-]+)\"");
        private static final Pattern CHEMIN = Pattern.compile("/keys/([a-z0-9-]+)/(wrapkey|unwrapkey)");

        static {
            try {
                SERVEUR = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            SERVEUR.createContext("/keys/", Coffre::repondre);
            SERVEUR.start();
        }

        static String uri(String nom) {
            return "http://127.0.0.1:" + SERVEUR.getAddress().getPort() + "/keys/" + nom;
        }

        private static void repondre(HttpExchange x) throws IOException {
            Matcher m = CHEMIN.matcher(x.getRequestURI().getPath());
            String corps = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Matcher v = VALEUR.matcher(corps);
            if (!("Bearer " + JETON).equals(x.getRequestHeaders().getFirst("Authorization")) || !m.matches() || !v.find()) {
                envoyer(x, 401, "{}");
                return;
            }
            String nom = m.group(1);
            if (REVOQUEES.contains(nom) || nom.startsWith("refusee")) {
                envoyer(x, 403, "{\"error\":{\"code\":\"Forbidden\"}}");
                return;
            }
            try {
                byte[] resultat = operer(nom, "wrapkey".equals(m.group(2)), Base64.getUrlDecoder().decode(v.group(1)));
                envoyer(x, 200, "{\"kid\":\"" + uri(nom) + "\",\"value\":\"" + Base64.getUrlEncoder().withoutPadding().encodeToString(resultat) + "\"}");
            } catch (GeneralSecurityException e) {
                envoyer(x, 400, "{}");
            }
        }

        private static byte[] operer(String nom, boolean envelopper, byte[] valeur) throws GeneralSecurityException {
            SecretKeySpec kek = new SecretKeySpec(CLES.computeIfAbsent(nom, n -> {
                byte[] k = new byte[32];
                new SecureRandom().nextBytes(k);
                return k;
            }), "AES");
            Cipher c = Cipher.getInstance("AESWrap");
            c.init(envelopper ? Cipher.WRAP_MODE : Cipher.UNWRAP_MODE, kek);
            return envelopper ? c.wrap(new SecretKeySpec(valeur, "AES")) : ((Key) c.unwrap(valeur, "AES", Cipher.SECRET_KEY)).getEncoded();
        }

        private static void envoyer(HttpExchange x, int statut, String json) throws IOException {
            byte[] octets = json.getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().set("Content-Type", "application/json");
            x.sendResponseHeaders(statut, octets.length);
            x.getResponseBody().write(octets);
            x.close();
        }

        @Bean
        @Primary
        JetonCoffre jetonCoffreEssai() {
            return () -> JETON;
        }
    }

    @Autowired
    Api api;

    @Autowired
    EtapesEnveloppe enveloppes;

    @Autowired
    EtapesEnveloppeDocument documents;

    @Autowired
    StockageBrut brut;

    @Autowired
    tools.jackson.databind.ObjectMapper json;

    /** Chaque scénario a sa propre organisation, mais les noms de clés se répètent : le coffre repart propre. */
    @Before("@VS-133")
    public void viderCoffre() {
        Coffre.CLES.clear();
        Coffre.REVOQUEES.clear();
    }

    private MockHttpServletResponse commeAdministrateur(String acteur, MockHttpServletRequestBuilder requete) throws Exception {
        UUID org = enveloppes.organisationDe(acteur);
        return api.executer(requete.with(jwt().jwt(j -> j.subject("admin-" + org).claim("org", org.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"))));
    }

    private MockHttpServletResponse retenir(String acteur, String uri) throws Exception {
        String coffre = enveloppes.code("coffre-cles", v -> "azure-key-vault".equals(v.path("code").asString()));
        return commeAdministrateur(acteur, put("/api/v1/organisation/data-key").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("coffre", coffre, "uriCle", uri))));
    }

    @Quand("l'administrateur de l'organisation de {string} retient la clé {string} de son coffre Azure")
    public void retientNom(String acteur, String nom) throws Exception {
        retenir(acteur, Coffre.uri(nom));
    }

    @Etantdonné("l'administrateur de l'organisation de {string} a retenu la clé {string} de son coffre Azure")
    public void aRetenu(String acteur, String nom) throws Exception {
        MockHttpServletResponse r = retenir(acteur, Coffre.uri(nom));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    }

    @Quand("l'administrateur de l'organisation de {string} retient la clé d'adresse {string} de son coffre Azure")
    public void retientAdresse(String acteur, String uri) throws Exception {
        retenir(acteur, uri);
    }

    @Quand("l'administrateur de l'organisation de {string} consulte la clé de l'organisation")
    public void consulter(String acteur) throws Exception {
        commeAdministrateur(acteur, get("/api/v1/organisation/data-key"));
    }

    @Alors("la clé de l'organisation de {string} est en version {int}")
    public void version(String acteur, int version) throws Exception {
        MockHttpServletResponse r = commeAdministrateur(acteur, get("/api/v1/organisation/data-key"));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        assertThat(api.corps().get("version").asInt()).isEqualTo(version);
        assertThat(r.getContentAsString()).doesNotContain("enveloppee");
    }

    @Quand("{string} tente de retenir une clé pour son organisation")
    public void parApplication(String acteur) throws Exception {
        enveloppes.appel(acteur, put("/api/v1/organisation/data-key"), Map.of("coffre", "azure-key-vault", "uriCle", Coffre.uri("cle-app")));
    }

    @Quand("l'organisation révoque la clé {string} dans son coffre")
    public void revoquer(String nom) {
        Coffre.REVOQUEES.add(nom);
    }

    @Quand("l'organisation rétablit la clé {string} dans son coffre")
    public void retablir(String nom) {
        Coffre.REVOQUEES.remove(nom);
    }

    @Alors("le document original est chiffré dans le stockage")
    public void chiffre() {
        String cle = enveloppes.base().queryForObject("SELECT cle_objet FROM version_document WHERE enveloppe_id = ?::uuid AND nature = 'original'",
                String.class, enveloppes.enveloppe());
        byte[] stocke = brut.lire(cle);
        assertThat(new String(stocke, 0, 4, StandardCharsets.US_ASCII)).isEqualTo("VSC1");
        assertThat(new String(stocke, StandardCharsets.ISO_8859_1)).doesNotContain("%PDF");
    }
}
