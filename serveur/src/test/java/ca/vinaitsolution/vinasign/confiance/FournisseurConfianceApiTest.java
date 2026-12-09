package ca.vinaitsolution.vinasign.confiance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest.Application;
import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import ca.vinaitsolution.vinasign.support.ReferentielsSql;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseDataSource;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * VS-157 — l'organisation choisit son fournisseur de confiance par juridiction, parmi les valeurs du référentiel
 * {@code fournisseur-confiance} ; sans choix, VinaSign Trust. Un fournisseur tiers est un adaptateur de la configuration :
 * ici, une autorité d'horodatage d'essai qui compte les demandes qu'elle reçoit et les refuse, ce qui prouve que la
 * signature de l'organisation passe bien par lui. Les fournisseurs d'essai sont propres à l'organisation et nommés à
 * chaque appel : la base est partagée.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresDeTest.class, ApplicationsDeTest.class, ReferentielsSql.class})
class FournisseurConfianceApiTest {

    private static final String RACINE = "/api/v1/trust-providers";
    private static final String ADAPTATEUR_TIERS = "tiers-essai";
    private static final AtomicInteger DEMANDES_TIERS = new AtomicInteger();

    @DynamicPropertySource
    static void configuration(DynamicPropertyRegistry r) throws Exception {
        Path dossier = Files.createTempDirectory("cachet-fournisseur");
        r.add("vinasign.cachet.fournisseur", () -> "pkcs12");
        r.add("vinasign.cachet.magasin", () -> Certificats.magasin(dossier, "RSA", "essai".toCharArray()).toString());
        r.add("vinasign.cachet.mot-de-passe", () -> "essai");
        HttpServer tsa = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        tsa.createContext("/tsa", echange -> {
            DEMANDES_TIERS.incrementAndGet();
            echange.sendResponseHeaders(503, -1);
            echange.close();
        });
        tsa.start();
        r.add("vinasign.confiance.fournisseurs.horodatage." + ADAPTATEUR_TIERS, () -> "http://127.0.0.1:" + tsa.getAddress().getPort() + "/tsa");
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ApplicationsDeTest applications;
    @Autowired ReferentielsSql referentiels;
    @Autowired @LiquibaseDataSource DataSource proprietaire;

    private static JwtRequestPostProcessor administrateur(UUID organisation) {
        return jwt().jwt(j -> j.subject("admin-" + organisation).claim("org", organisation.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"));
    }

    private JsonNode corps(MockHttpServletResponse r) throws Exception {
        return json.readTree(r.getContentAsString(StandardCharsets.UTF_8));
    }

    private MockHttpServletResponse consulter(UUID organisation) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get(RACINE).with(administrateur(organisation))).andReturn().getResponse();
    }

    private MockHttpServletResponse choisir(UUID organisation, String juridiction, String fournisseur) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.put(RACINE + "/" + juridiction).with(administrateur(organisation))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("fournisseur", fournisseur))))
                .andReturn().getResponse();
    }

    private JsonNode pour(UUID organisation, String juridiction) throws Exception {
        for (JsonNode vue : corps(consulter(organisation))) {
            if (vue.get("juridiction").asText().equals(juridiction)) {
                return vue;
            }
        }
        throw new AssertionError("Juridiction absente : " + juridiction);
    }

    /** Juridictions et fournisseur par défaut, découverts par l'API des référentiels. */
    private List<String> codes(String type) throws Exception {
        List<String> codes = new ArrayList<>();
        corps(mvc.perform(MockMvcRequestBuilders.get("/api/v1/referentiels/" + type)).andReturn().getResponse()).get("valeurs")
                .forEach(v -> codes.add(v.get("code").asText()));
        return codes;
    }

    private String fournisseurTiers(UUID organisation, String adaptateur, String juridictions) {
        String code = "tiers-" + UUID.randomUUID().toString().substring(0, 8);
        referentiels.ajouterValeurOrganisation("fournisseur-confiance", organisation, new ValeurReferentiel(new CodeReferentiel(code),
                Libelles.de(Map.of("fr", "Tiers d'essai")), 50, Map.of("adaptateur", adaptateur, "juridictions", juridictions), true));
        return code;
    }

    private MockHttpServletResponse signerEmpreinte(Application a) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post("/api/v1/empreintes/signature")
                .with(jwt().jwt(j -> j.subject(a.clientId()).claim("org", a.organisation().toString()).claim("client_id", a.clientId()))
                        .authorities(new SimpleGrantedAuthority("SCOPE_empreintes-signer")))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("sha256", "ab".repeat(32)))))
                .andReturn().getResponse();
    }

    private void refuse(MockHttpServletResponse r, int statut, String type) throws Exception {
        assertEquals(statut, r.getStatus(), r.getContentAsString());
        assertTrue(corps(r).get("type").asText().endsWith(type), r.getContentAsString());
    }

    @Test
    void sans_choix_chaque_juridiction_du_referentiel_est_servie_par_le_fournisseur_par_defaut() throws Exception {
        UUID organisation = applications.enregistrer().organisation();
        MockHttpServletResponse r = consulter(organisation);
        assertEquals(200, r.getStatus(), r.getContentAsString());
        List<String> juridictions = new ArrayList<>();
        corps(r).forEach(vue -> {
            juridictions.add(vue.get("juridiction").asText());
            assertEquals("vinasign-trust", vue.get("fournisseur").asText());
            assertFalse(vue.get("choisi").asBoolean());
        });
        assertEquals(codes("juridiction"), juridictions);
        assertTrue(codes("fournisseur-confiance").contains("vinasign-trust"));
    }

    @Test
    void un_tiers_ajoute_en_base_et_choisi_signe_pour_l_organisation_jusqu_a_son_retour_au_defaut() throws Exception {
        Application a = applications.enregistrer("empreintes-signer");
        String juridiction = codes("juridiction").get(0);
        String tiers = fournisseurTiers(a.organisation(), ADAPTATEUR_TIERS, juridiction);

        MockHttpServletResponse choix = choisir(a.organisation(), juridiction, tiers);
        assertEquals(200, choix.getStatus(), choix.getContentAsString());
        assertTrue(pour(a.organisation(), juridiction).get("choisi").asBoolean());
        assertEquals(tiers, pour(a.organisation(), juridiction).get("fournisseur").asText());
        assertEquals(1, new JdbcTemplate(proprietaire).queryForObject("SELECT count(*) FROM journal_audit WHERE tenant_id = ? "
                + "AND action = 'fournisseur-confiance-choisi' AND cible = ?", Integer.class, a.organisation(), juridiction + ":" + tiers));

        int avant = DEMANDES_TIERS.get();
        Exception echec = assertThrows(Exception.class, () -> signerEmpreinte(a), "l'autorité du tiers refuse : la signature échoue franchement");
        assertTrue(echec.getCause().getMessage().contains("Autorité d'horodatage indisponible"), echec.toString());
        assertTrue(DEMANDES_TIERS.get() > avant, "la signature de l'organisation est passée par l'adaptateur du tiers");

        assertEquals(200, choisir(a.organisation(), juridiction, "vinasign-trust").getStatus());
        int apres = DEMANDES_TIERS.get();
        assertEquals(200, signerEmpreinte(a).getStatus());
        assertEquals(apres, DEMANDES_TIERS.get());
    }

    @Test
    void un_fournisseur_retire_de_la_base_rend_la_main_au_defaut_sans_redeploiement() throws Exception {
        UUID organisation = applications.enregistrer().organisation();
        String juridiction = codes("juridiction").get(0);
        String tiers = fournisseurTiers(organisation, ADAPTATEUR_TIERS, "");
        assertEquals(200, choisir(organisation, juridiction, tiers).getStatus());
        referentiels.retirerValeur("fournisseur-confiance", tiers);
        JsonNode vue = pour(organisation, juridiction);
        assertEquals("vinasign-trust", vue.get("fournisseur").asText());
        assertFalse(vue.get("choisi").asBoolean());
    }

    @Test
    void les_choix_impossibles_sont_refuses_et_ceux_d_une_organisation_ne_se_voient_pas_d_une_autre() throws Exception {
        UUID organisation = applications.enregistrer().organisation();
        List<String> juridictions = codes("juridiction");
        String seulementPremiere = fournisseurTiers(organisation, ADAPTATEUR_TIERS, juridictions.get(0));
        String sansAdaptateur = fournisseurTiers(organisation, "adaptateur-absent", "");

        refuse(choisir(organisation, juridictions.get(0), "inexistant"), 422, "fournisseur-confiance-inconnu");
        refuse(choisir(organisation, juridictions.get(1), seulementPremiere), 422, "fournisseur-hors-juridiction");
        refuse(choisir(organisation, juridictions.get(0), sansAdaptateur), 422, "fournisseur-non-configure");
        refuse(choisir(organisation, "juridiction-inconnue", "vinasign-trust"), 422, "valeur-referentiel-inconnue");
        assertEquals(400, choisir(organisation, "Hors-Format", "vinasign-trust").getStatus());
        assertEquals(400, choisir(organisation, juridictions.get(0), "Hors Format").getStatus());

        UUID autre = applications.enregistrer().organisation();
        refuse(choisir(autre, juridictions.get(0), seulementPremiere), 422, "fournisseur-confiance-inconnu");
        assertFalse(pour(autre, juridictions.get(0)).get("choisi").asBoolean());
    }

    @Test
    void seul_l_administrateur_de_l_organisation_choisit() throws Exception {
        Application a = applications.enregistrer("empreintes-signer");
        assertEquals(403, mvc.perform(MockMvcRequestBuilders.get(RACINE)
                .with(jwt().jwt(j -> j.subject(a.clientId()).claim("org", a.organisation().toString()).claim("client_id", a.clientId()))
                        .authorities(new SimpleGrantedAuthority("SCOPE_empreintes-signer")))).andReturn().getResponse().getStatus());
        assertEquals(401, mvc.perform(MockMvcRequestBuilders.get(RACINE)).andReturn().getResponse().getStatus());
    }
}
