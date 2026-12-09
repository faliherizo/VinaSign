package ca.vinaitsolution.vinasign.bdd;

import static ca.vinaitsolution.vinasign.support.ApplicationsDeTest.assertion;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ca.vinaitsolution.vinasign.acces.infrastructure.securite.JetonsProprietes;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.SignedJWT;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseDataSource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

/**
 * Applications clientes. Les organisations et les clés sont désignées par un nom de scénario ; leurs identifiants sont
 * générés (aucun identifiant en dur). Environnement et portée sont découverts par l'API des référentiels.
 */
public class EtapesApplications {

    @Autowired
    Api api;

    @Autowired
    ApplicationsDeTest donnees;

    @Autowired
    JetonsProprietes proprietes;

    @Autowired
    @LiquibaseDataSource
    DataSource proprietaire;

    private final Map<String, UUID> organisations = new HashMap<>();
    private final Map<String, RSAKey> cles = new HashMap<>();
    /** Application de chaque clé (son clientId) et organisation de chaque application. */
    private final Map<String, String> applicationDeCle = new HashMap<>();
    private final Map<String, String> organisationDeApplication = new HashMap<>();
    private String application;
    private String environnementDemande;
    private String jeton;
    private String listeApplications;

    private RSAKey cle(String nom) {
        return cles.computeIfAbsent(nom, n -> ApplicationsDeTest.nouvelleCle());
    }

    private static JwtRequestPostProcessor administrateurDe(UUID organisation) {
        return jwt().jwt(j -> j.subject("admin-" + organisation).claim("org", organisation.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"));
    }

    private String premierCode(String referentiel) throws Exception {
        return api.json().readTree(api.executer(get("/api/v1/referentiels/" + referentiel)).getContentAsString())
                .get("valeurs").get(0).get("code").asText();
    }

    private MockHttpServletResponse enregistrer(JwtRequestPostProcessor qui, RSAKey cle) throws Exception {
        environnementDemande = premierCode("environnement-application");
        ObjectNode corps = api.json().createObjectNode().put("nom", "Système RH").put("environnement", environnementDemande)
                .put("jwks", new JWKSet(cle.toPublicJWK()).toString());
        corps.putArray("portees").add(premierCode("portee-api"));
        corps.putArray("origines").add("https://rh.exemple.ca");
        return api.executer(post("/api/v1/applications").with(qui).contentType(MediaType.APPLICATION_JSON)
                .content(api.json().writeValueAsString(corps)));
    }

    private MockHttpServletResponse demanderJeton(String clientId, RSAKey cle) throws Exception {
        Instant t = Instant.now();
        return api.executer(post("/oauth2/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("grant_type", "client_credentials").param("client_id", clientId)
                .param("client_assertion_type", "urn:ietf:params:oauth:client-assertion-type:jwt-bearer")
                .param("client_assertion", assertion(cle, clientId, clientId, proprietes.emetteur(), UUID.randomUUID().toString(), t,
                        t.plusSeconds(60))));
    }

    @Etantdonné("une organisation active {string}")
    public void organisation(String nom) {
        UUID id = UUID.randomUUID();
        donnees.organisationActive(id);
        organisations.put(nom, id);
    }

    @Quand("l'administrateur de {string} enregistre une application avec sa clé {string}")
    public void enregistrerApplication(String organisation, String cle) throws Exception {
        MockHttpServletResponse r = enregistrer(administrateurDe(organisations.get(organisation)), cle(cle));
        if (r.getStatus() == 201) {
            application = api.corps().get("clientId").asText();
            applicationDeCle.put(cle, application);
            organisationDeApplication.put(application, organisation);
        }
    }

    @Etantdonné("l'administrateur de {string} a enregistré une application avec sa clé {string}")
    public void applicationEnregistree(String organisation, String cle) throws Exception {
        enregistrerApplication(organisation, cle);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(201);
    }

    @Quand("une application de {string} tente d'enregistrer une application")
    public void applicationEnregistre(String organisation) throws Exception {
        enregistrer(jwt().jwt(j -> j.claim("org", organisations.get(organisation).toString()))
                .authorities(new SimpleGrantedAuthority("SCOPE_enveloppes-creer")), cle("intrus"));
    }

    @Alors("la vue de l'application ne contient aucune clé")
    public void sansCle() throws Exception {
        assertThat(api.reponse().getContentAsString()).doesNotContain("\"n\"").doesNotContain("\"d\"");
    }

    @Alors("l'application obtient un jeton avec la clé {string}")
    @Etantdonné("l'application a obtenu un jeton avec la clé {string}")
    public void obtientJeton(String cle) throws Exception {
        MockHttpServletResponse r = demanderJeton(application, cle(cle));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        jeton = api.corps().get("access_token").asText();
    }

    @Alors("l'application n'obtient pas de jeton avec la clé {string}")
    public void pasDeJeton(String cle) throws Exception {
        assertThat(demanderJeton(application, cle(cle)).getStatus()).isEqualTo(401);
    }

    @Alors("le jeton porte l'organisation {string} et l'environnement demandé")
    public void revendications(String organisation) throws Exception {
        var revendications = SignedJWT.parse(jeton).getJWTClaimsSet();
        assertThat(revendications.getStringClaim("org")).isEqualTo(organisations.get(organisation).toString());
        assertThat(revendications.getStringClaim("env")).isEqualTo(environnementDemande);
    }

    @Alors("l'enregistrement est tracé au journal d'audit de {string}")
    public void audit(String organisation) {
        assertThat(new JdbcTemplate(proprietaire).queryForObject(
                "SELECT count(*) FROM journal_audit WHERE tenant_id = ? AND action = 'application-enregistree' AND cible = ?",
                Integer.class, organisations.get(organisation), application)).isEqualTo(1);
    }

    @Quand("l'administrateur de {string} liste ses applications")
    public void lister(String organisation) throws Exception {
        listeApplications = api.executer(get("/api/v1/applications").with(administrateurDe(organisations.get(organisation))))
                .getContentAsString(StandardCharsets.UTF_8);
    }

    @Alors("la liste contient l'application de la clé {string} et pas celle de la clé {string}")
    public void listeCloisonnee(String sienne, String autre) {
        assertThat(listeApplications).contains(applicationDeCle.get(sienne)).doesNotContain(applicationDeCle.get(autre));
    }

    private void publier(String organisation, String clientId, String nomsCles) throws Exception {
        List<JWK> publiques = Arrays.stream(nomsCles.split(",\\s*")).map(n -> (JWK) cle(n).toPublicJWK()).toList();
        ObjectNode corps = api.json().createObjectNode().put("jwks", new JWKSet(publiques).toString());
        api.executer(put("/api/v1/applications/" + clientId + "/cles").with(administrateurDe(organisations.get(organisation)))
                .contentType(MediaType.APPLICATION_JSON).content(api.json().writeValueAsString(corps)));
    }

    @Quand("l'administrateur de {string} publie les clés {string}")
    public void publierCles(String organisation, String nomsCles) throws Exception {
        String clientId = applicationDeCle.get(nomsCles.split(",\\s*")[0]);
        publier(organisation, clientId == null ? application : clientId, nomsCles);
        if (clientId != null) {
            application = clientId;
        }
    }

    @Quand("l'administrateur de {string} publie pour l'application de {string} la clé {string}")
    public void publierAilleurs(String organisation, String proprietaireApplication, String cle) throws Exception {
        String clientId = organisationDeApplication.entrySet().stream().filter(e -> e.getValue().equals(proprietaireApplication))
                .map(Map.Entry::getKey).findFirst().orElseThrow();
        publier(organisation, clientId, cle);
        application = clientId;
        assertThat(api.corps().get("type").asText()).endsWith("/application-introuvable");
    }

    @Quand("l'administrateur de {string} révoque l'application")
    public void revoquer(String organisation) throws Exception {
        api.executer(post("/api/v1/applications/" + application + "/revocation").with(administrateurDe(organisations.get(organisation))));
    }

    @Alors("le jeton déjà émis est refusé comme « application-revoquee »")
    public void jetonRevoque() throws Exception {
        MockHttpServletResponse r = api.executer(get("/api/v1/jeton").header("Authorization", "Bearer " + jeton));
        assertThat(r.getStatus()).isEqualTo(403);
        JsonNode corps = api.corps();
        assertThat(corps.get("type").asText()).endsWith("/application-revoquee");
    }
}
