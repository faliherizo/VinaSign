package ca.vinaitsolution.vinasign.confiance;

import static ca.vinaitsolution.vinasign.confiance.ConsoleConfianceApiTest.CONSOLE;
import static ca.vinaitsolution.vinasign.confiance.ConsoleConfianceApiTest.demande;
import static ca.vinaitsolution.vinasign.confiance.ConsoleConfianceApiTest.role;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.CertificatEmis;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ConsulterJournalConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.DeciderRevocation;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.DemanderRevocation;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.EntreeJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ExploitationConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.LireReferentielsConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OperateurCourant;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OuvrirIncidentConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SuivreIncidentsConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SuivreRevocations;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SuperviserConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite;
import ca.vinaitsolution.vinasign.confiance.exploitation.ServicesConfianceEnMemoire;
import ca.vinaitsolution.vinasign.confiance.infrastructure.jdbc.AnnuaireOperateursJdbc;
import ca.vinaitsolution.vinasign.confiance.infrastructure.securite.ProfilActeurJeton;
import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * VS-174, VS-155, VS-164 — console active, services de confiance tenus en mémoire mais annuaire des opérateurs sur la
 * vraie base : deux officiers, la règle des deux personnes de bout en bout, le nom de chacun affiché à l'autre.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresDeTest.class, ConsoleConfianceActiveApiTest.ConsoleEnMemoire.class})
class ConsoleConfianceActiveApiTest {

    private static final JwtRequestPostProcessor OFFICIER_A = role("officier-a", "officier-securite");
    private static final JwtRequestPostProcessor OFFICIER_B = role("officier-b", "officier-securite");
    private static final JwtRequestPostProcessor AUDITEUR = role("auditeur-a", "auditeur-interne");

    @TestConfiguration
    static class ConsoleEnMemoire {

        @Bean
        ServicesConfianceEnMemoire servicesConfianceEnMemoire() {
            ServicesConfianceEnMemoire s = new ServicesConfianceEnMemoire();
            s.certificats.add(new CertificatEmis("signatures", "4f2a", "cachet-organisation", ServicesConfianceEnMemoire.LE,
                    ServicesConfianceEnMemoire.LE.plusSeconds(86400 * 365L), "valide", null, null, "CN=Clinique"));
            s.journal.add(new EntreeJournal(1, "2027-03-10T05:00:00Z", "crl-publiee", "systeme", "signatures.1284", Map.of(), "00", "ab"));
            s.sites.add(SupervisionSite.injoignable("b", ServicesConfianceEnMemoire.LE));
            return s;
        }

        @Bean
        ExploitationConfiance exploitationConfiance(ServicesConfianceEnMemoire s, ActeurCourant acteur, JdbcClient jdbc, Clock horloge) {
            AnnuaireOperateursJdbc annuaire = new AnnuaireOperateursJdbc(jdbc, horloge);
            OperateurCourant operateur = new OperateurCourant(acteur, new ProfilActeurJeton(), annuaire);
            return new ExploitationConfiance(new SuperviserConfiance(s), new SuivreRevocations(new SuivreRevocations.Services(s, s, annuaire), operateur),
                    new DemanderRevocation(s, operateur), new DeciderRevocation(s, operateur), new ConsulterJournalConfiance(s, annuaire),
                    new LireReferentielsConfiance(s, Set.of("motif-revocation")),
                    new OuvrirIncidentConfiance(s, operateur), new SuivreIncidentsConfiance(s, annuaire, operateur));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcClient jdbc;
    @Autowired Clock horloge;

    private MockHttpServletResponse executer(MockHttpServletRequestBuilder requete, JwtRequestPostProcessor qui) throws Exception {
        return mvc.perform(requete.with(qui)).andReturn().getResponse();
    }

    private JsonNode lu(MockHttpServletResponse r) throws Exception {
        return json.readTree(r.getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void deux_officiers_revoquent_ensemble_et_chacun_voit_le_nom_de_l_autre() throws Exception {
        assertThat(lu(executer(get(CONSOLE + "/certificates/4F:2A"), OFFICIER_A)).get(0).get("titulaire").asString()).isEqualTo("CN=Clinique");

        MockHttpServletResponse cree = executer(demande("{\"autorite\":\"signatures\",\"numero\":\"4F:2A\",\"motif\":\"compromission-cle\","
                + "\"dateCompromission\":\"2027-03-09T22:00:00Z\"}"), OFFICIER_A);
        assertThat(cree.getStatus()).isEqualTo(201);
        JsonNode demande = lu(cree);
        String id = demande.get("operation").get("id").asString();
        assertThat(demande.get("demandeeParMoi").asBoolean()).isTrue();
        assertThat(demande.get("operation").get("parametres").get("numero").asString()).isEqualTo("4f2a");

        assertThat(executer(post(CONSOLE + "/revocations/" + id + "/confirmation"), OFFICIER_A).getStatus())
                .as("la personne qui demande ne confirme pas").isEqualTo(403);
        JsonNode attente = lu(executer(get(CONSOLE + "/revocations"), OFFICIER_B));
        assertThat(attente.get(0).get("proposeurNom").asString()).isEqualTo("Personne officier-a");
        assertThat(attente.get(0).get("demandeeParMoi").asBoolean()).isFalse();

        JsonNode confirmee = lu(executer(post(CONSOLE + "/revocations/" + id + "/confirmation"), OFFICIER_B));
        assertThat(confirmee.get("operation").get("etat").asString()).isEqualTo("approuvee");
        assertThat(confirmee.get("decideurNom").asString()).isEqualTo("Personne officier-b");
        assertThat(executer(post(CONSOLE + "/revocations/" + id + "/rejection"), OFFICIER_B).getStatus()).isEqualTo(409);
        assertThat(lu(executer(get(CONSOLE + "/revocations/" + id), OFFICIER_A)).get("decideurNom").asString()).isEqualTo("Personne officier-b");
    }

    @Test
    void une_demande_rejetee_par_la_seconde_personne_est_close() throws Exception {
        String id = lu(executer(demande("{\"autorite\":\"signatures\",\"numero\":\"4f2a\",\"motif\":\"remplace\"}"), OFFICIER_A))
                .get("operation").get("id").asString();
        assertThat(lu(executer(post(CONSOLE + "/revocations/" + id + "/rejection"), OFFICIER_B)).get("operation").get("etat").asString())
                .isEqualTo("rejetee");
        assertThat(executer(get(CONSOLE + "/certificates/ff"), OFFICIER_A).getStatus()).as("numéro inconnu").isEqualTo(404);
    }

    @Test
    void l_auditeur_lit_le_journal_le_verifie_et_l_exporte() throws Exception {
        JsonNode page = lu(executer(get(CONSOLE + "/journal?operation=crl-publiee&du=2027-03-01&au=2027-03-10"), AUDITEUR));
        assertThat(page.get("page").get("entrees").get(0).get("objet").asString()).isEqualTo("signatures.1284");
        assertThat(lu(executer(get(CONSOLE + "/journal/verification"), AUDITEUR)).get("integre").asBoolean()).isTrue();
        MockHttpServletResponse export = executer(get(CONSOLE + "/journal/export?depuis=1"), AUDITEUR);
        assertThat(export.getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains("journal-confiance.json");
        assertThat(export.getContentAsString(StandardCharsets.UTF_8)).contains("vinasign-journal-confiance/2");
        assertThat(executer(get(CONSOLE + "/journal?limite=500"), AUDITEUR).getStatus()).as("page bornée").isEqualTo(400);
    }

    @Test
    void l_auditeur_depose_un_export_et_lit_le_verdict_un_corps_vide_ou_trop_volumineux_est_refuse() throws Exception {
        JsonNode verdict = lu(executer(verification("{\"format\":\"vinasign-journal-confiance/2\"}".getBytes(StandardCharsets.UTF_8)), AUDITEUR));
        assertThat(verdict.get("verdict").asString()).isEqualTo("integre");
        assertThat(verdict.get("ancrages").get(0).get("rang").asLong()).isEqualTo(1);
        assertThat(lu(executer(verification("{}".getBytes(StandardCharsets.UTF_8)), OFFICIER_A)).get("rupture").asLong()).isEqualTo(2);
        MockHttpServletResponse vide = executer(verification(new byte[0]), AUDITEUR);
        assertThat(vide.getStatus()).isEqualTo(422);
        assertThat(vide.getContentAsString(StandardCharsets.UTF_8)).contains("export-journal-illisible");
        MockHttpServletResponse trop = executer(verification(new byte[ConsulterJournalConfiance.TAILLE_MAXIMALE_EXPORT + 1]), AUDITEUR);
        assertThat(trop.getStatus()).isEqualTo(422);
        assertThat(trop.getContentAsString(StandardCharsets.UTF_8)).contains("export-journal-trop-volumineux");
    }

    private static MockHttpServletRequestBuilder verification(byte[] corps) {
        return post(CONSOLE + "/journal/export/verification").contentType(MediaType.APPLICATION_JSON).content(corps);
    }

    @Test
    void la_supervision_et_les_referentiels_offerts_sont_lus_un_referentiel_non_offert_est_introuvable() throws Exception {
        JsonNode sites = lu(executer(get(CONSOLE + "/supervision"), AUDITEUR));
        assertThat(sites.get(0).get("joignable").asBoolean()).isFalse();
        assertThat(lu(executer(get(CONSOLE + "/referentials/motif-revocation"), AUDITEUR)).get(0).get("code").asString())
                .isEqualTo("compromission-cle");
        assertThat(executer(get(CONSOLE + "/referentials/canal"), AUDITEUR).getStatus()).isEqualTo(404);
    }

    @Test
    void l_officier_ouvre_un_incident_que_les_autres_roles_lisent_sous_son_nom() throws Exception {
        MockHttpServletResponse ouvert = executer(ConsoleConfianceApiTest.incident(
                "{\"cause\":\"cle-unite-horodatage\",\"site\":\"b\",\"autorite\":\"tsa-b\",\"description\":\"Clé TSA exposée.\"}"), OFFICIER_A);
        assertThat(ouvert.getStatus()).isEqualTo(201);
        JsonNode vue = lu(ouvert);
        assertThat(vue.get("ouvertParMoi").asBoolean()).isTrue();
        assertThat(vue.get("declarantNom").asString()).isEqualTo("Personne officier-a");
        assertThat(vue.get("incident").get("site").asString()).isEqualTo("b");
        assertThat(vue.get("incident").get("autorite").asString()).isEqualTo("tsa-b");
        assertThat(vue.get("incident").get("procedure").get("section").asString()).isEqualTo("3");

        JsonNode lus = lu(executer(get(CONSOLE + "/incidents"), AUDITEUR));
        assertThat(lus.get(0).get("declarantNom").asString()).isEqualTo("Personne officier-a");
        assertThat(lus.get(0).get("ouvertParMoi").asBoolean()).isFalse();

        MockHttpServletResponse courriel = executer(ConsoleConfianceApiTest.incident(
                "{\"cause\":\"autre\",\"description\":\"Prévenir m.roy@vina.ca\"}"), OFFICIER_A);
        assertThat(courriel.getStatus()).as("refus des services relayé").isIn(400, 422);
        assertThat(courriel.getContentAsString(StandardCharsets.UTF_8)).contains("parametres-confiance-invalides").doesNotContain("m.roy");
    }

    @Test
    void l_annuaire_tronque_un_nom_trop_long_et_ne_consulte_pas_la_base_pour_aucun_identifiant() {
        AnnuaireOperateursJdbc annuaire = new AnnuaireOperateursJdbc(jdbc, horloge);
        annuaire.retenir("officier-long", "N".repeat(250));

        assertThat(annuaire.noms(Set.of("officier-long"))).containsEntry("officier-long", "N".repeat(200));
        assertThat(annuaire.noms(Set.of())).isEmpty();
    }
}
