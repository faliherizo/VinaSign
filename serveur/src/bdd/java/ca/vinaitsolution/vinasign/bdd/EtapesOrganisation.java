package ca.vinaitsolution.vinasign.bdd;

import static ca.vinaitsolution.vinasign.support.ApplicationsDeTest.assertion;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ca.vinaitsolution.vinasign.acces.infrastructure.securite.JetonsProprietes;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest.Application;
import tools.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Organisations administrées par la plateforme, plan, et marque de l'organisation. */
public class EtapesOrganisation {

    /** Signature d'un fichier PNG : le plus petit contenu reconnu comme une image PNG. */
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};

    @Autowired
    Api api;

    @Autowired
    tools.jackson.databind.ObjectMapper json;

    @Autowired
    org.springframework.test.web.servlet.MockMvc mvc;

    @Autowired
    EtapesSession session;

    @Autowired
    ApplicationsDeTest applications;

    @Autowired
    JetonsProprietes proprietes;

    private final String administrateurPlateforme = "admin-plateforme-" + UUID.randomUUID();
    private final Map<String, UUID> organisations = new HashMap<>();
    private final Map<String, Application> applicationsDe = new HashMap<>();
    private final Map<String, String> jetons = new HashMap<>();
    private String sousDomaine;

    /** Référence du jeton de l'administrateur de la plateforme de ce scénario. */
    String administrateurPlateforme() {
        return administrateurPlateforme;
    }

    JwtRequestPostProcessor plateforme() {
        return jwt().jwt(j -> j.subject(administrateurPlateforme)).authorities(new SimpleGrantedAuthority("ROLE_administrateur-plateforme"));
    }

    private MockHttpServletResponse commePlateforme(MockHttpServletRequestBuilder r, String corps) throws Exception {
        r = r.with(plateforme()).contentType(MediaType.APPLICATION_JSON);
        if (corps != null) {
            r = r.content(corps);
        }
        return api.executer(r);
    }

    // ---- Administration des organisations ----

    @Quand("l'administrateur de la plateforme crée l'organisation {string}")
    public void creer(String nom) throws Exception {
        MockHttpServletResponse r = commePlateforme(post("/api/v1/organisations"), json.writeValueAsString(Map.of("nom", nom)));
        if (r.getStatus() == 201) {
            UUID id = UUID.fromString(api.corps().get("id").asString());
            organisations.put(nom, id);
            assertThat(r.getHeader("Location")).isEqualTo("/api/v1/organisations/" + id);
        }
    }

    @Etantdonné("l'administrateur de la plateforme a créé l'organisation {string}")
    public void creee(String nom) throws Exception {
        creer(nom);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(201);
    }

    @Quand("l'administrateur de la plateforme consulte l'organisation {string}")
    public void consulter(String nom) throws Exception {
        commePlateforme(get("/api/v1/organisations/" + organisations.get(nom)), null);
    }

    @Alors("l'organisation {string} est active, avec sa date de création")
    public void active(String nom) throws Exception {
        JsonNode o = api.corps();
        assertThat(o.get("nom").asString()).isEqualTo(nom);
        assertThat(o.get("statut").asString()).isEqualTo("active");
        assertThat(o.hasNonNull("creeLe")).isTrue();
    }

    @Quand("l'administrateur de la plateforme suspend l'organisation {string}")
    public void suspendre(String nom) throws Exception {
        commePlateforme(post("/api/v1/organisations/" + organisations.get(nom) + "/suspension"), null);
    }

    @Quand("l'administrateur de la plateforme réactive l'organisation {string}")
    public void reactiver(String nom) throws Exception {
        commePlateforme(post("/api/v1/organisations/" + organisations.get(nom) + "/reactivation"), null);
    }

    @Quand("l'administrateur de la plateforme suspend une organisation inconnue")
    public void suspendreInconnue() throws Exception {
        commePlateforme(post("/api/v1/organisations/" + UUID.randomUUID() + "/suspension"), null);
    }

    @Alors("l'organisation rendue a le statut {string}")
    public void statutOrganisation(String statut) throws Exception {
        assertThat(api.corps().get("statut").asString()).isEqualTo(statut);
    }

    @Quand("l'administrateur de la plateforme crée une organisation sans nom")
    public void sansNom() throws Exception {
        commePlateforme(post("/api/v1/organisations"), "{\"nom\":\"\"}");
    }

    @Quand("l'administrateur de la plateforme crée une organisation au nom démesuré")
    public void nomDemesure() throws Exception {
        commePlateforme(post("/api/v1/organisations"), json.writeValueAsString(Map.of("nom", "x".repeat(201))));
    }

    @Quand("une application cliente tente de créer une organisation")
    public void applicationCree() throws Exception {
        api.executer(post("/api/v1/organisations").with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_" + session.portees().get(0))))
                .contentType(MediaType.APPLICATION_JSON).content("{\"nom\":\"Intruse\"}"));
    }

    @Quand("une application cliente tente de suspendre l'organisation {string}")
    public void applicationSuspend(String nom) throws Exception {
        api.executer(post("/api/v1/organisations/" + organisations.get(nom) + "/suspension")
                .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_" + session.portees().get(0)))));
    }

    @Quand("un appel anonyme tente de créer une organisation")
    public void anonymeCree() throws Exception {
        api.executer(post("/api/v1/organisations").contentType(MediaType.APPLICATION_JSON).content("{\"nom\":\"Anonyme\"}"));
    }

    @Alors("la création, la suspension et la réactivation de {string} sont consignées au journal d'audit, l'administrateur de la plateforme pour acteur")
    public void audit(String nom) {
        UUID id = organisations.get(nom);
        List<Map<String, Object>> lignes = session.base().queryForList("SELECT acteur, action, cible FROM journal_audit WHERE tenant_id = ?", id);
        assertThat(lignes.stream().map(l -> (String) l.get("action")).sorted().toList())
                .containsExactly("organisation-creee", "organisation-reactivee", "organisation-suspendue");
        assertThat(lignes).allSatisfy(l -> {
            assertThat(l.get("acteur")).isEqualTo(administrateurPlateforme);
            assertThat(l.get("cible")).isEqualTo(id.toString());
        });
    }

    // ---- Effet sur les applications de l'organisation ----

    private MockHttpServletResponse demanderJeton(Application a) throws Exception {
        Instant t = Instant.now();
        return api.executer(post("/oauth2/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("grant_type", "client_credentials").param("client_id", a.clientId())
                .param("client_assertion_type", "urn:ietf:params:oauth:client-assertion-type:jwt-bearer")
                .param("client_assertion", assertion(a.cle(), a.clientId(), a.clientId(), proprietes.emetteur(), UUID.randomUUID().toString(), t,
                        t.plusSeconds(60))));
    }

    @Etantdonné("une application de l'organisation {string} a obtenu un jeton d'accès")
    public void applicationAvecJeton(String nom) throws Exception {
        Application a = applications.enregistrer(organisations.get(nom), session.portees().get(0));
        applicationsDe.put(nom, a);
        MockHttpServletResponse r = demanderJeton(a);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        jetons.put(nom, api.corps().get("access_token").asString());
    }

    private MockHttpServletResponse appelAvecJeton(String nom) throws Exception {
        return api.executer(get("/api/v1/jeton").header("Authorization", "Bearer " + jetons.get(nom)));
    }

    @Alors("le jeton déjà émis de l'application de {string} est refusé : organisation suspendue")
    public void jetonRefuse(String nom) throws Exception {
        assertThat(appelAvecJeton(nom).getStatus()).isEqualTo(403);
        assertThat(api.reponse().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(api.corps().get("type").asString()).endsWith("/organisation-suspendue");
    }

    @Alors("l'application de {string} n'obtient aucun nouveau jeton")
    public void aucunNouveauJeton(String nom) throws Exception {
        assertThat(demanderJeton(applicationsDe.get(nom)).getStatus()).isEqualTo(401);
    }

    @Alors("l'application de {string} retrouve l'accès avec son jeton et en obtient un nouveau")
    public void accesRetrouve(String nom) throws Exception {
        assertThat(appelAvecJeton(nom).getStatus()).isEqualTo(200);
        assertThat(demanderJeton(applicationsDe.get(nom)).getStatus()).isEqualTo(200);
    }

    // ---- Plan ----

    @Alors("l'organisation créée a le plan par défaut du référentiel")
    public void planParDefaut() throws Exception {
        String plan = api.corps().get("plan").asString();
        assertThat(plan).isEqualTo(session.codeOu("plan", v -> "true".equals(v.path("attributs").path("parDefaut").asString())));
    }

    @Quand("l'administrateur de la plateforme passe l'organisation {string} au dernier plan du référentiel")
    public void dernierPlan(String nom) throws Exception {
        List<JsonNode> plans = session.valeurs("plan");
        commePlateforme(put("/api/v1/organisations/" + organisations.get(nom) + "/plan"),
                json.writeValueAsString(Map.of("plan", plans.get(plans.size() - 1).get("code").asString())));
    }

    @Alors("l'organisation rendue est au dernier plan du référentiel")
    public void auDernierPlan() throws Exception {
        List<JsonNode> plans = session.valeurs("plan");
        assertThat(api.corps().get("plan").asString()).isEqualTo(plans.get(plans.size() - 1).get("code").asString());
    }

    @Quand("l'administrateur de la plateforme passe l'organisation {string} à un plan absent du référentiel")
    public void planInconnu(String nom) throws Exception {
        commePlateforme(put("/api/v1/organisations/" + organisations.get(nom) + "/plan"),
                json.writeValueAsString(Map.of("plan", "plan-" + UUID.randomUUID())));
    }

    // ---- Marque ----

    private static String logoPng() {
        return Base64.getEncoder().encodeToString(PNG);
    }

    private MockHttpServletResponse definirMarque(JwtRequestPostProcessor qui, String couleur, String logo, String sd) throws Exception {
        Map<String, Object> m = new HashMap<>(Map.of("nomAffiche", "Clinique Nord", "couleurPrimaire", couleur));
        if (logo != null) {
            m.put("logo", logo);
        }
        if (sd != null) {
            m.put("sousDomaine", sd);
        }
        return api.executer(put("/api/v1/branding").with(qui).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(m)));
    }

    @Quand("l'application d'envoi définit sa marque de couleur {string}, avec un logo PNG et un sous-domaine libre")
    public void marqueComplete(String couleur) throws Exception {
        sousDomaine = "nord-" + UUID.randomUUID().toString().substring(0, 8);
        definirMarque(session.jetonApplication(), couleur, logoPng(), sousDomaine);
    }

    @Quand("l'application d'envoi définit sa marque de couleur {string}, avec un logo PNG")
    public void marqueAvecLogo(String couleur) throws Exception {
        definirMarque(session.jetonApplication(), couleur, logoPng(), null);
    }

    @Quand("l'application d'envoi définit sa marque de couleur {string}")
    public void marqueCouleur(String couleur) throws Exception {
        definirMarque(session.jetonApplication(), couleur, null, null);
    }

    @Quand("l'application d'envoi définit sa marque de couleur {string}, avec un logo qui n'est pas du base64")
    public void logoIllisible(String couleur) throws Exception {
        definirMarque(session.jetonApplication(), couleur, "pas du base64 !", null);
    }

    @Quand("l'application d'envoi définit sa marque de couleur {string}, avec un logo qui n'est pas une image PNG")
    public void logoPasPng(String couleur) throws Exception {
        definirMarque(session.jetonApplication(), couleur, Base64.getEncoder().encodeToString(new byte[] {1, 2, 3, 4}), null);
    }

    @Quand("l'application d'envoi lit sa marque")
    public void lireMarque() throws Exception {
        api.executer(get("/api/v1/branding").with(session.jetonApplication()));
    }

    @Alors("la marque relue porte la couleur {string}, le logo et le sous-domaine définis")
    public void marqueRelue(String couleur) throws Exception {
        lireMarque();
        JsonNode m = api.corps();
        assertThat(m.get("couleurPrimaire").asString()).isEqualTo(couleur);
        assertThat(m.get("logo").asString()).isEqualTo(logoPng());
        assertThat(m.get("sousDomaine").asString()).isEqualTo(sousDomaine);
    }

    @Alors("la marque relue porte la couleur {string}")
    public void couleurRelue(String couleur) throws Exception {
        lireMarque();
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(api.corps().get("couleurPrimaire").asString()).isEqualTo(couleur);
    }

    private Application voisine;

    @Quand("une application d'une autre organisation lit sa marque")
    public void autreLit() throws Exception {
        voisine = voisine == null ? session.nouvelleApplication("Organisation voisine") : voisine;
        api.executer(get("/api/v1/branding").with(session.jetonApplication(voisine, session.portees())));
    }

    @Quand("une application d'une autre organisation définit une marque au même sous-domaine")
    public void autreMemeSousDomaine() throws Exception {
        voisine = voisine == null ? session.nouvelleApplication("Organisation voisine") : voisine;
        definirMarque(session.jetonApplication(voisine, session.portees()), "#000000", null, sousDomaine);
    }

    @Quand("une application d'une autre organisation définit une marque sans logo")
    public void autreSansLogo() throws Exception {
        voisine = voisine == null ? session.nouvelleApplication("Organisation voisine") : voisine;
        definirMarque(session.jetonApplication(voisine, session.portees()), "#000000", " ", null);
    }

    @Alors("la marque de l'autre organisation n'a pas de logo")
    public void sansLogo() throws Exception {
        autreLit();
        assertThat(api.corps().hasNonNull("logo")).isFalse();
    }

    @Quand("l'application d'envoi, sans la portée {string}, lit sa marque")
    public void lireSansPortee(String portee) throws Exception {
        String retiree = session.code("portee-api", portee);
        api.executer(get("/api/v1/branding").with(session.jetonApplication(session.application(),
                session.portees().stream().filter(p -> !p.equals(retiree)).toList())));
    }

    @Quand("l'administrateur de l'organisation de l'application d'envoi lit sa marque au portail")
    public void administrateurLit() throws Exception {
        UUID org = session.application().organisation();
        api.executer(get("/api/v1/branding").with(jwt().jwt(j -> j.subject("admin-" + UUID.randomUUID()).claim("org", org.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"))));
    }

    @Alors("la session de {string} présente la marque de l'organisation, logo compris")
    public void marqueAuSignataire(String nom) {
        JsonNode v = session.vue(nom);
        assertThat(v.at("/marque/nomAffiche").asString()).isEqualTo("Clinique Nord");
        assertThat(v.at("/marque/couleurPrimaire").asString()).isNotBlank();
        assertThat(v.at("/marque/logo").asString()).isEqualTo("data:image/png;base64," + logoPng());
    }
}
