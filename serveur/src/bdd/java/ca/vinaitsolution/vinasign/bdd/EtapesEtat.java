package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import tools.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

/**
 * Page d'état publique et incidents publiés par l'exploitation. Impacts, composants et phases sont découverts dans leurs
 * référentiels : le premier impact est l'état normal, le dernier le plus grave ; la phase de clôture porte l'attribut
 * {@code cloture}.
 */
public class EtapesEtat {

    @Autowired
    Api api;

    @Autowired
    tools.jackson.databind.ObjectMapper json;

    @Autowired
    org.springframework.test.web.servlet.MockMvc mvc;

    @Autowired
    EtapesSession session;

    @Autowired
    EtapesOrganisation organisation;

    private String incident;

    private List<String> codes(String referentiel) throws Exception {
        return session.valeurs(referentiel).stream().map(v -> v.get("code").asString()).toList();
    }

    private String normal() throws Exception {
        return codes("impact-incident").get(0);
    }

    private String grave() throws Exception {
        List<String> impacts = codes("impact-incident");
        return impacts.get(impacts.size() - 1);
    }

    private MockHttpServletResponse poster(String url, Object corps, JwtRequestPostProcessor qui) throws Exception {
        var r = post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps));
        return api.executer(qui == null ? r : r.with(qui));
    }

    private Map<String, Object> incidentSur(String composant) throws Exception {
        return Map.of("titre", Map.of("fr", "Lenteurs", "en", "Slowness"), "impact", grave(), "composants", List.of(composant),
                "communication", Map.of("phase", codes("phase-incident").get(0), "message", Map.of("fr", "Nous enquêtons.")));
    }

    private JsonNode etat() throws Exception {
        MockHttpServletResponse r = api.executer(get("/api/v1/availability"));
        assertThat(r.getStatus()).as("public, sans jeton").isEqualTo(200);
        assertThat(r.getHeader("Cache-Control")).contains("max-age=60");
        return api.corps();
    }

    @Etantdonné("aucun incident n'est publié")
    public void aucunIncident() {
        session.base().update("DELETE FROM incident_mise_a_jour");
        session.base().update("DELETE FROM incident");
    }

    @Alors("la page d'état publique annonce l'état normal pour chacun des composants du référentiel")
    public void etatNormal() throws Exception {
        JsonNode e = etat();
        assertThat(e.get("impact").asString()).isEqualTo(normal());
        assertThat(e.get("composants").size()).isEqualTo(codes("composant-service").size());
        assertThat(codes("objectif-service")).as("objectifs de service publiés").isNotEmpty();
    }

    @Quand("l'administrateur de la plateforme ouvre un incident de l'impact le plus grave sur le premier composant")
    public void ouvrir() throws Exception {
        MockHttpServletResponse r = poster("/api/v1/platform/incidents", incidentSur(codes("composant-service").get(0)), organisation.plateforme());
        if (r.getStatus() == 201) {
            incident = api.corps().get("id").asString();
        }
    }

    @Alors("la page d'état annonce l'impact le plus grave, sur ce composant seulement, et l'incident dans chaque langue")
    public void etatDegrade() throws Exception {
        List<String> composants = codes("composant-service");
        JsonNode e = etat();
        assertThat(e.get("impact").asString()).isEqualTo(grave());
        assertThat(e.at("/composants/" + composants.get(0)).asString()).isEqualTo(grave());
        assertThat(e.at("/composants/" + composants.get(composants.size() - 1)).asString()).isEqualTo(normal());
        assertThat(e.at("/incidents/0/titre/en").asString()).isEqualTo("Slowness");
        assertThat(e.at("/incidents/0/titre/fr").asString()).isEqualTo("Lenteurs");
    }

    private void publier(String phase) throws Exception {
        poster("/api/v1/platform/incidents/" + incident + "/updates", Map.of("phase", phase, "message", Map.of("fr", "Suivi.")), organisation.plateforme());
    }

    @Quand("l'administrateur de la plateforme publie une mise à jour à la phase suivante")
    public void phaseSuivante() throws Exception {
        publier(codes("phase-incident").get(1));
    }

    @Quand("l'administrateur de la plateforme publie une mise à jour à la phase de clôture")
    public void cloture() throws Exception {
        publier(session.codeOu("phase-incident", v -> "true".equals(v.path("attributs").path("cloture").asString())));
    }

    @Quand("l'administrateur de la plateforme publie une mise à jour à la première phase")
    public void premierePhase() throws Exception {
        publier(codes("phase-incident").get(0));
    }

    @Alors("l'incident est clos")
    public void clos() throws Exception {
        assertThat(api.corps().get("fin").isNull()).as(api.reponse().getContentAsString()).isFalse();
    }

    @Alors("la page d'état revient à l'état normal et conserve l'historique des {int} communications")
    public void retourNormal(int communications) throws Exception {
        JsonNode e = etat();
        assertThat(e.get("impact").asString()).isEqualTo(normal());
        assertThat(e.at("/incidents/0/misesAJour").size()).isEqualTo(communications);
    }

    @Quand("un administrateur d'organisation ouvre un incident")
    public void parOrganisation() throws Exception {
        poster("/api/v1/platform/incidents", incidentSur(codes("composant-service").get(0)),
                jwt().authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation")));
    }

    @Quand("un appel anonyme ouvre un incident")
    public void anonyme() throws Exception {
        poster("/api/v1/platform/incidents", incidentSur(codes("composant-service").get(0)), null);
    }

    @Quand("l'administrateur de la plateforme ouvre un incident sur un composant absent du référentiel")
    public void composantInconnu() throws Exception {
        poster("/api/v1/platform/incidents", incidentSur("inconnu-" + UUID.randomUUID().toString().substring(0, 8)), organisation.plateforme());
    }

    @Quand("l'administrateur de la plateforme publie une mise à jour d'un incident inconnu")
    public void incidentInconnu() throws Exception {
        incident = UUID.randomUUID().toString();
        premierePhase();
    }

    @Quand("l'administrateur de la plateforme ouvre un incident sans impact ni composant")
    public void incomplet() throws Exception {
        Map<String, Object> corps = new HashMap<>();
        corps.put("titre", Map.of());
        poster("/api/v1/platform/incidents", corps, organisation.plateforme());
    }

    private boolean indisponibilite(JsonNode impact) {
        return "true".equals(impact.path("attributs").path("indisponibilite").asString());
    }

    @Etantdonné("une panne d'une journée, close il y a deux jours, a été publiée sur le premier composant")
    public void pannePassee() throws Exception {
        Instant maintenant = Instant.now();
        session.base().update("INSERT INTO incident (id, titre, impact, composants, debut, fin) VALUES (?, ?::jsonb, ?, ?::text[], ?, ?)",
                UUID.randomUUID(), "{\"fr\":\"Panne\"}", session.codeOu("impact-incident", this::indisponibilite),
                "{" + codes("composant-service").get(0) + "}", Timestamp.from(maintenant.minus(Duration.ofDays(3))),
                Timestamp.from(maintenant.minus(Duration.ofDays(2))));
    }

    @Alors("pour chaque objectif de disponibilité, la page d'état publie la mesure de chaque composant sur la période de l'objectif, avec sa méthode")
    public void mesuresPubliees() throws Exception {
        JsonNode mesures = etat().get("mesures");
        List<String> methodes = codes("methode-mesure");
        List<JsonNode> objectifs = session.valeurs("objectif-service").stream()
                .filter(o -> "disponibilite".equals(o.path("attributs").path("indicateur").asString())).toList();
        assertThat(objectifs).as("au moins un objectif de disponibilité publié").isNotEmpty();
        for (JsonNode o : objectifs) {
            List<JsonNode> parObjectif = mesures.valueStream().filter(m -> o.get("code").asString().equals(m.get("objectif").asString())).toList();
            assertThat(parObjectif).hasSize(codes("composant-service").size());
            parObjectif.forEach(m -> {
                assertThat(m.get("periode").asString()).isEqualTo(o.path("attributs").path("periode").asString());
                assertThat(methodes).contains(m.get("methode").asString());
            });
        }
    }

    @Alors("la mesure du premier composant est sous 100 % et celle du dernier est entière")
    public void mesuresComparees() throws Exception {
        List<String> composants = codes("composant-service");
        JsonNode mesures = etat().get("mesures");
        assertThat(mesure(mesures, composants.get(0)).decimalValue()).isLessThan(new BigDecimal("100"));
        assertThat(mesure(mesures, composants.get(composants.size() - 1)).decimalValue()).isEqualByComparingTo("100");
    }

    private static JsonNode mesure(JsonNode mesures, String composant) {
        return mesures.valueStream().filter(m -> composant.equals(m.get("composant").asString())).findFirst().orElseThrow().get("mesure");
    }
}
