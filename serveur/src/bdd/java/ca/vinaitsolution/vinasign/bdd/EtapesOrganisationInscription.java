package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.support.DnsDeTest;
import com.fasterxml.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.net.SocketException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Inscription en libre-service, politique « production » : le domaine se prouve par un enregistrement TXT servi par un
 * DNS local d'essai, puis l'administrateur de la plateforme valide ou refuse. Le lien de confirmation est lu dans le
 * courriel déposé pour le demandeur.
 */
public class EtapesOrganisationInscription {

    private static final Pattern JETON = Pattern.compile("jeton=([A-Za-z0-9_-]+)");

    /** Politique d'inscription « production » et DNS d'essai. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Dns {

        static final DnsDeTest SERVEUR = demarrer();

        private static DnsDeTest demarrer() {
            try {
                return new DnsDeTest();
            } catch (SocketException e) {
                throw new IllegalStateException(e);
            }
        }

        @Bean
        DynamicPropertyRegistrar bddInscriptionProduction() {
            return r -> {
                r.add("vinasign.inscription.mode", () -> "production");
                r.add("vinasign.inscription.dns", SERVEUR::adresse);
            };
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
    EtapesOrganisation organisation;

    @Autowired
    EtapesNotification notification;

    private final String domaine = "d" + UUID.randomUUID().toString().substring(0, 8) + ".exemple.ca";
    private final Map<String, String> courriels = new HashMap<>();
    private final Map<String, String> organisations = new HashMap<>();
    private final Map<String, String> langues = new HashMap<>();
    private final Map<String, String> demandes = new HashMap<>();
    private JsonNode confirmee;

    /** Identifiant de la demande de ce demandeur : celui de l'organisation née de son acceptation. */
    String demande(String nom) {
        return demandes.get(nom);
    }

    /** Nom d'organisation demandé par ce demandeur. */
    String organisationDe(String nom) {
        return organisations.get(nom);
    }

    private MockHttpServletResponse poster(String url, Object corps) throws Exception {
        return api.executer(post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps)));
    }

    private String courriel(String nom) {
        return courriels.computeIfAbsent(nom, n -> n.toLowerCase(java.util.Locale.ROOT) + "@" + domaine);
    }

    private String dernierCourriel(String nom, String colonne) {
        return session.base().queryForObject("SELECT " + colonne + " FROM courriel_sortant WHERE destinataire = ? ORDER BY cree_le DESC LIMIT 1",
                String.class, courriel(nom));
    }

    private int courrielsDe(String nom) {
        return session.base().queryForObject("SELECT count(*) FROM courriel_sortant WHERE destinataire = ?", Integer.class, courriel(nom));
    }

    private String jeton(String nom) {
        Matcher m = JETON.matcher(dernierCourriel(nom, "corps"));
        assertThat(m.find()).as("le lien de confirmation figure dans le courriel").isTrue();
        return m.group(1);
    }

    @Quand("{string} demande l'inscription de l'organisation {string} sans domaine")
    public void sansDomaine(String nom, String organisationDemandee) throws Exception {
        poster("/api/v1/signup", Map.of("organisation", organisationDemandee, "courriel", courriel(nom), "langue", session.code("langue", "fr")));
    }

    @Quand("{string} demande l'inscription de l'organisation {string} pour son domaine, en {string}")
    public void demande(String nom, String organisationDemandee, String langue) throws Exception {
        organisations.put(nom, organisationDemandee);
        langues.put(nom, session.code("langue", langue));
        poster("/api/v1/signup", Map.of("organisation", organisationDemandee, "courriel", courriel(nom), "domaine", domaine, "langue", langues.get(nom)));
    }

    @Etantdonné("{string} a demandé l'inscription de l'organisation {string} pour son domaine, en {string}")
    public void aDemande(String nom, String organisationDemandee, String langue) throws Exception {
        demande(nom, organisationDemandee, langue);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(202);
    }

    @Quand("{string} demande l'inscription dans une langue absente du référentiel")
    public void langueInconnue(String nom) throws Exception {
        poster("/api/v1/signup", Map.of("organisation", "x", "courriel", courriel(nom), "domaine", domaine, "langue", "francais"));
    }

    @Alors("{string} a reçu un seul lien de confirmation, au sujet du modèle {string} dans sa langue")
    public void lienRecu(String nom, String modele) throws Exception {
        assertThat(courrielsDe(nom)).isEqualTo(1);
        assertThat(dernierCourriel(nom, "sujet")).isEqualTo(notification.modele(modele + "-sujet", langues.get(nom),
                Map.of("organisation", organisations.get(nom))));
        assertThat(jeton(nom)).isNotBlank();
    }

    @Quand("{string} consulte sa demande d'inscription")
    public void consulte(String nom) throws Exception {
        poster("/api/v1/signup/consultation", Map.of("jeton", jeton(nom)));
        if (api.reponse().getStatus() == 200) {
            demandes.put(nom, api.corps().get("id").asText());
        }
    }

    @Quand("on consulte une demande d'inscription avec un lien inconnu")
    public void consulteInconnu() throws Exception {
        poster("/api/v1/signup/consultation", Map.of("jeton", "inconnu-" + UUID.randomUUID()));
    }

    @Quand("{string} confirme son courriel")
    public void confirme(String nom) throws Exception {
        poster("/api/v1/signup/confirmation", Map.of("jeton", jeton(nom)));
        if (api.reponse().getStatus() == 200) {
            confirmee = api.corps();
            demandes.put(nom, confirmee.get("id").asText());
        }
    }

    @Alors("la demande d'inscription est à l'étape {string}")
    public void etape(String etape) throws Exception {
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
        assertThat(api.corps().get("etape").asText()).isEqualTo(etape);
    }

    @Alors("l'enregistrement DNS à publier est propre au domaine demandé")
    public void enregistrementDns() {
        assertThat(confirmee.get("enregistrementDns").asText()).isEqualTo("_vinasign-verification." + domaine);
        assertThat(confirmee.get("valeurDns").asText()).isNotBlank();
    }

    @Quand("{string} demande la vérification de son domaine")
    public void verifierDomaine(String nom) throws Exception {
        poster("/api/v1/signup/domain-verification", Map.of("jeton", jeton(nom)));
    }

    @Etantdonné("l'enregistrement DNS demandé est publié")
    public void publie() {
        Dns.SERVEUR.publier(confirmee.get("enregistrementDns").asText(), confirmee.get("valeurDns").asText());
    }

    @Alors("aucune organisation n'existe encore pour la demande de {string}")
    public void pasEncore(String nom) {
        assertThat(session.base().queryForObject("SELECT count(*) FROM organisation WHERE id = ?::uuid", Integer.class, demandes.get(nom))).isZero();
    }

    @Alors("l'administrateur de la plateforme voit la demande de {string} parmi celles à valider")
    public void aValider(String nom) throws Exception {
        MockHttpServletResponse r = api.executer(get("/api/v1/platform/signups").with(organisation.plateforme()));
        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(r.getContentAsString()).contains(demandes.get(nom));
    }

    @Quand("un appel sans rôle de plateforme liste les demandes à valider")
    public void sansRole() throws Exception {
        api.executer(get("/api/v1/platform/signups").with(jwt()));
    }

    @Quand("l'administrateur de la plateforme valide la demande de {string}")
    public void valide(String nom) throws Exception {
        api.executer(post("/api/v1/platform/signups/" + demandes.get(nom) + "/approval").with(organisation.plateforme()));
    }

    @Quand("l'administrateur de la plateforme refuse la demande de {string}, pour doublon")
    public void refuse(String nom) throws Exception {
        api.executer(post("/api/v1/platform/signups/" + demandes.get(nom) + "/rejection").with(organisation.plateforme())
                .contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"Doublon\"}"));
    }

    @Quand("l'administrateur de la plateforme valide une demande inconnue")
    public void valideInconnue() throws Exception {
        api.executer(post("/api/v1/platform/signups/" + UUID.randomUUID() + "/approval").with(organisation.plateforme()));
    }

    @Alors("l'organisation demandée par {string} existe, et {string} en est invité administrateur")
    public void organisationCreee(String nom, String meme) throws Exception {
        String id = demandes.get(nom);
        assertThat(session.base().queryForObject("SELECT nom FROM organisation WHERE id = ?::uuid", String.class, id)).isEqualTo(organisations.get(nom));
        assertThat(session.base().queryForObject("SELECT roles::text FROM utilisateur_portail WHERE tenant_id = ?::uuid AND courriel = ?", String.class,
                id, courriel(meme))).isEqualTo("{" + session.code("role-portail", "administrateur-organisation") + "}");
    }

    @Alors("le courriel de confirmation de {string} appartient à l'organisation demandée")
    public void courrielRattache(String nom) {
        assertThat(dernierCourriel(nom, "tenant_id::text")).isEqualTo(demandes.get(nom));
    }

    @Etantdonné("le lien de confirmation de {string} a expiré")
    public void lienExpire(String nom) {
        session.base().update("UPDATE inscription SET jeton_expire_le = now() - interval '1 second' WHERE courriel = ?", courriel(nom));
    }

    @Alors("{string} a reçu un nouveau lien de confirmation et sa première demande est refusée")
    public void nouveauLien(String nom) {
        assertThat(courrielsDe(nom)).isEqualTo(2);
        assertThat(session.base().queryForObject("SELECT etat FROM inscription WHERE courriel = ? ORDER BY cree_le LIMIT 1", String.class,
                courriel(nom))).isEqualTo("refusee");
    }

    @Alors("{string} n'a reçu qu'un seul lien de confirmation")
    public void unSeul(String nom) {
        assertThat(courrielsDe(nom)).isEqualTo(1);
    }
}
