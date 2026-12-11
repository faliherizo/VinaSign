package ca.vinaitsolution.vinasign.etat;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import ca.vinaitsolution.vinasign.support.ReferentielsSql;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseDataSource;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * VS-124 — l'administrateur de la plateforme publie un incident ; la page d'état publique en déduit l'impact de chaque
 * composant et l'impact global, puis l'historique ; les codes viennent des référentiels, découverts par l'API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresDeTest.class, ReferentielsSql.class})
class EtatApiTest {

    private static final JwtRequestPostProcessor PLATEFORME = jwt().jwt(j -> j.subject("exploitation"))
            .authorities(new SimpleGrantedAuthority("ROLE_administrateur-plateforme"));

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired @LiquibaseDataSource DataSource proprietaire;

    @BeforeEach
    void vider() {
        new JdbcTemplate(proprietaire).update("DELETE FROM incident_mise_a_jour");
        new JdbcTemplate(proprietaire).update("DELETE FROM incident");
    }

    private JsonNode corps(MockHttpServletResponse r) throws Exception {
        return json.readTree(r.getContentAsString(StandardCharsets.UTF_8));
    }

    private List<String> codes(String referentiel) throws Exception {
        List<String> codes = new ArrayList<>();
        corps(mvc.perform(MockMvcRequestBuilders.get("/api/v1/referentiels/" + referentiel)).andReturn().getResponse()).get("valeurs")
                .forEach(v -> codes.add(v.get("code").asString()));
        return codes;
    }

    private MockHttpServletResponse poster(String url, Object corps, JwtRequestPostProcessor qui) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(url).with(qui).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps)))
                .andReturn().getResponse();
    }

    private JsonNode etat() throws Exception {
        MockHttpServletResponse r = mvc.perform(MockMvcRequestBuilders.get("/api/v1/availability")).andReturn().getResponse();
        assertEquals(200, r.getStatus(), "public, sans jeton");
        assertTrue(r.getHeader("Cache-Control").contains("max-age=60"));
        return corps(r);
    }

    @Test
    void un_incident_publie_change_l_etat_puis_entre_dans_l_historique() throws Exception {
        List<String> impacts = codes("impact-incident");
        List<String> composants = codes("composant-service");
        List<String> phases = codes("phase-incident");
        String normal = impacts.get(0);
        String grave = impacts.get(impacts.size() - 1);
        String touche = composants.get(0);
        JsonNode avant = etat();
        assertEquals(normal, avant.get("impact").asString());
        assertEquals(composants.size(), avant.get("composants").size());
        assertTrue(codes("objectif-service").size() >= 1, "objectifs de service publiés par référentiel");

        MockHttpServletResponse ouvert = poster("/api/v1/platform/incidents", Map.of("titre", Map.of("fr", "Lenteurs", "en", "Slowness"),
                "impact", grave, "composants", List.of(touche), "communication", Map.of("phase", phases.get(0), "message", Map.of("fr", "Nous enquêtons."))),
                PLATEFORME);
        assertEquals(201, ouvert.getStatus(), ouvert.getContentAsString());
        String id = corps(ouvert).get("id").asString();
        JsonNode pendant = etat();
        assertEquals(grave, pendant.get("impact").asString());
        assertEquals(grave, pendant.at("/composants/" + touche).asString());
        assertEquals(normal, pendant.at("/composants/" + composants.get(composants.size() - 1)).asString(), "autre composant épargné");
        assertEquals("Slowness", pendant.at("/incidents/0/titre/en").asString());

        String cloture = phases.get(phases.size() - 1);
        assertEquals(200, poster("/api/v1/platform/incidents/" + id + "/updates", Map.of("phase", phases.get(1), "message", Map.of("fr", "Cause trouvée.")),
                PLATEFORME).getStatus());
        MockHttpServletResponse resolu = poster("/api/v1/platform/incidents/" + id + "/updates", Map.of("phase", cloture,
                "message", Map.of("fr", "Résolu.")), PLATEFORME);
        assertFalse(corps(resolu).get("fin").isNull(), resolu.getContentAsString());
        JsonNode apres = etat();
        assertEquals(normal, apres.get("impact").asString());
        assertEquals(3, apres.at("/incidents/0/misesAJour").size(), "historique conservé");
        assertEquals(409, poster("/api/v1/platform/incidents/" + id + "/updates", Map.of("phase", phases.get(0), "message", Map.of("fr", "x")),
                PLATEFORME).getStatus(), "incident résolu : figé");
    }

    private List<JsonNode> valeurs(String referentiel) throws Exception {
        List<JsonNode> valeurs = new ArrayList<>();
        corps(mvc.perform(MockMvcRequestBuilders.get("/api/v1/referentiels/" + referentiel)).andReturn().getResponse()).get("valeurs").forEach(valeurs::add);
        return valeurs;
    }

    /** Incident publié par le passé : l'API date un incident de l'instant de sa publication, d'où l'écriture directe. */
    private void incidentPasse(String impact, String composant, Instant debut, Instant fin) {
        new JdbcTemplate(proprietaire).update("INSERT INTO incident (id, titre, impact, composants, debut, fin) VALUES (?, ?::jsonb, ?, ?::text[], ?, ?)",
                UUID.randomUUID(), "{\"fr\":\"Panne passée\"}", impact, "{" + composant + "}", Timestamp.from(debut), Timestamp.from(fin));
    }

    @Test
    void la_disponibilite_mesuree_est_publiee_a_cote_de_la_cible_avec_sa_methode() throws Exception {
        JsonNode objectif = valeurs("objectif-service").stream().filter(v -> "disponibilite".equals(v.at("/attributs/indicateur").asString()))
                .findFirst().orElseThrow(() -> new AssertionError("aucun objectif de disponibilité publié"));
        String panne = valeurs("impact-incident").stream().filter(v -> "true".equals(v.at("/attributs/indisponibilite").asString()))
                .map(v -> v.get("code").asString()).findFirst().orElseThrow();
        String degrade = valeurs("impact-incident").stream().filter(v -> !"true".equals(v.at("/attributs/indisponibilite").asString()))
                .map(v -> v.get("code").asString()).reduce((a, b) -> b).orElseThrow();
        List<String> composants = codes("composant-service");
        String touche = composants.get(0);
        String epargne = composants.get(composants.size() - 1);
        Duration periode = Duration.parse(objectif.at("/attributs/periode").asString());
        Instant maintenant = Instant.now();
        incidentPasse(panne, touche, maintenant.minus(Duration.ofDays(3)), maintenant.minus(Duration.ofDays(2)));
        incidentPasse(degrade, epargne, maintenant.minus(Duration.ofDays(3)), maintenant.minus(Duration.ofDays(2)));
        incidentPasse(panne, touche, maintenant.minus(periode).minus(Duration.ofDays(5)), maintenant.minus(periode).minus(Duration.ofDays(4)));

        JsonNode mesures = etat().get("mesures");
        String code = objectif.get("code").asString();
        JsonNode mesureTouche = mesure(mesures, code, touche);
        BigDecimal attendue = BigDecimal.ONE.subtract(BigDecimal.valueOf(Duration.ofDays(1).toSeconds())
                .divide(BigDecimal.valueOf(periode.toSeconds()), 10, java.math.RoundingMode.DOWN)).multiply(BigDecimal.valueOf(100))
                .setScale(3, java.math.RoundingMode.DOWN);
        assertEquals(attendue, mesureTouche.get("mesure").decimalValue(), "un jour de panne sur la période ; l'incident d'avant la période ignoré");
        assertEquals(attendue.compareTo(new BigDecimal(objectif.at("/attributs/cible").asString())) >= 0, mesureTouche.get("atteint").asBoolean());
        assertEquals(objectif.at("/attributs/periode").asString(), mesureTouche.get("periode").asString());
        assertTrue(codes("methode-mesure").contains(mesureTouche.get("methode").asString()), "méthode annoncée, libellée par son référentiel");
        assertEquals(0, new BigDecimal("100").compareTo(mesure(mesures, code, epargne).get("mesure").decimalValue()),
                "un impact qui ne compte pas comme indisponibilité laisse la mesure entière");
        assertEquals(composants.size(), mesures.valueStream().filter(m -> code.equals(m.get("objectif").asString())).count(), "une mesure par composant");
    }

    private static JsonNode mesure(JsonNode mesures, String objectif, String composant) {
        return mesures.valueStream().filter(m -> objectif.equals(m.get("objectif").asString()) && composant.equals(m.get("composant").asString()))
                .findFirst().orElseThrow(() -> new AssertionError("mesure absente : " + objectif + " / " + composant));
    }

    @Test
    void seule_la_plateforme_publie_et_seulement_des_codes_connus() throws Exception {
        Map<String, Object> incident = Map.of("titre", Map.of("fr", "x"), "impact", codes("impact-incident").get(1),
                "composants", List.of(codes("composant-service").get(0)), "communication", Map.of("phase", codes("phase-incident").get(0),
                        "message", Map.of("fr", "x")));
        JwtRequestPostProcessor organisation = jwt().authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"));
        assertEquals(403, poster("/api/v1/platform/incidents", incident, organisation).getStatus());
        assertEquals(401, mvc.perform(MockMvcRequestBuilders.post("/api/v1/platform/incidents").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(incident))).andReturn().getResponse().getStatus());
        Map<String, Object> inconnu = new java.util.HashMap<>(incident);
        inconnu.put("composants", List.of("composant-inexistant"));
        assertEquals(422, poster("/api/v1/platform/incidents", inconnu, PLATEFORME).getStatus());
        assertEquals(404, poster("/api/v1/platform/incidents/" + java.util.UUID.randomUUID() + "/updates",
                Map.of("phase", codes("phase-incident").get(0), "message", Map.of("fr", "x")), PLATEFORME).getStatus());
        assertEquals(400, poster("/api/v1/platform/incidents", Map.of("titre", Map.of()), PLATEFORME).getStatus());
    }
}
