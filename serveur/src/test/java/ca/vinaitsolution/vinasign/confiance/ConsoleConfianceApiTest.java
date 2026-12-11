package ca.vinaitsolution.vinasign.confiance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * VS-ADR-016 — console de la confiance sans services raccordés (configuration par défaut) : chaque route existe, gardée
 * par son rôle de la plateforme, et répond « introuvable » avec un type stable. Le parcours actif est dans
 * {@link ConsoleConfianceActiveApiTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDeTest.class)
class ConsoleConfianceApiTest {

    static final String CONSOLE = "/api/v1/platform/trust";

    static JwtRequestPostProcessor role(String sujet, String role) {
        return jwt().jwt(j -> j.subject(sujet).claim("name", "Personne " + sujet)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    static MockHttpServletRequestBuilder demande(String corps) {
        return post(CONSOLE + "/revocations").contentType(MediaType.APPLICATION_JSON).content(corps);
    }

    private static final String DEMANDE = "{\"autorite\":\"signatures\",\"numero\":\"4f2a\",\"motif\":\"remplace\"}";
    private static final String INCIDENT = "{\"cause\":\"derive-horloge\",\"site\":\"b\",\"description\":\"Écart de 142 ms.\"}";

    static MockHttpServletRequestBuilder incident(String corps) {
        return post(CONSOLE + "/incidents").contentType(MediaType.APPLICATION_JSON).content(corps);
    }
    private static final JwtRequestPostProcessor OFFICIER = role("officier-a", "officier-securite");
    private static final JwtRequestPostProcessor AUDITEUR = role("auditeur-a", "auditeur-interne");
    private static final JwtRequestPostProcessor OPERATEUR = role("operateur-a", "operateur-enregistrement");
    private static final JwtRequestPostProcessor ADMINISTRATEUR = role("exploitation", "administrateur-plateforme");

    @Autowired MockMvc mvc;

    private MockHttpServletResponse executer(MockHttpServletRequestBuilder requete) throws Exception {
        return mvc.perform(requete).andReturn().getResponse();
    }

    private int statut(MockHttpServletRequestBuilder requete, JwtRequestPostProcessor qui) throws Exception {
        return executer(requete.with(qui)).getStatus();
    }

    private static List<MockHttpServletRequestBuilder> routes() {
        UUID id = UUID.randomUUID();
        return List.of(get(CONSOLE + "/supervision"), get(CONSOLE + "/referentials/motif-revocation"), get(CONSOLE + "/certificates/4f2a"),
                get(CONSOLE + "/revocations"), get(CONSOLE + "/revocations/" + id), demande(DEMANDE),
                post(CONSOLE + "/revocations/" + id + "/confirmation"), post(CONSOLE + "/revocations/" + id + "/rejection"),
                get(CONSOLE + "/journal"), get(CONSOLE + "/journal/verification"), get(CONSOLE + "/journal/export"),
                post(CONSOLE + "/journal/export/verification").contentType(MediaType.APPLICATION_JSON).content("{}"),
                get(CONSOLE + "/incidents"), incident(INCIDENT));
    }

    @Test
    void sans_jeton_toute_route_est_refusee() throws Exception {
        for (MockHttpServletRequestBuilder requete : routes()) {
            assertThat(executer(requete).getStatus()).isEqualTo(401);
        }
    }

    @Test
    void l_administrateur_de_la_plateforme_n_y_a_pas_acces() throws Exception {
        for (MockHttpServletRequestBuilder requete : routes()) {
            assertThat(statut(requete, ADMINISTRATEUR)).isEqualTo(403);
        }
    }

    @Test
    void chaque_role_voit_sa_part_seulement() throws Exception {
        assertThat(statut(get(CONSOLE + "/supervision"), OPERATEUR)).as("supervision ouverte aux lecteurs").isEqualTo(404);
        assertThat(statut(get(CONSOLE + "/revocations"), OPERATEUR)).as("révocation réservée à l'officier").isEqualTo(403);
        assertThat(statut(demande(DEMANDE), AUDITEUR)).isEqualTo(403);
        assertThat(statut(get(CONSOLE + "/journal"), OPERATEUR)).as("journal réservé à l'officier et à l'auditeur").isEqualTo(403);
        assertThat(statut(get(CONSOLE + "/journal"), AUDITEUR)).isEqualTo(404);
        assertThat(statut(post(CONSOLE + "/journal/export/verification").contentType(MediaType.APPLICATION_JSON).content("{}"), OPERATEUR))
                .as("vérification d'un export réservée comme le journal").isEqualTo(403);
        assertThat(statut(get(CONSOLE + "/incidents"), OPERATEUR)).as("incidents lus par les trois rôles").isEqualTo(404);
        assertThat(statut(incident(INCIDENT), OPERATEUR)).as("ouverture réservée à l'officier de sécurité").isEqualTo(403);
        assertThat(statut(incident(INCIDENT), AUDITEUR)).isEqualTo(403);
    }

    @Test
    void sans_services_raccordes_chaque_route_repond_introuvable_avec_son_type() throws Exception {
        for (MockHttpServletRequestBuilder requete : routes()) {
            MockHttpServletResponse r = executer(requete.with(OFFICIER));
            assertThat(r.getStatus()).isEqualTo(404);
            assertThat(r.getContentAsString(StandardCharsets.UTF_8)).contains("console-confiance-inactive");
        }
    }

    @Test
    void une_demande_mal_formee_est_refusee_avant_tout_appel() throws Exception {
        assertThat(statut(demande("{\"autorite\":\"Signatures\",\"numero\":\"4f2a\",\"motif\":\"remplace\"}"), OFFICIER)).isEqualTo(400);
        assertThat(statut(demande("{\"autorite\":\"signatures\",\"numero\":\" \",\"motif\":\"remplace\"}"), OFFICIER)).isEqualTo(400);
        assertThat(statut(demande("{\"autorite\":\"signatures\",\"numero\":\"4f2a\"}"), OFFICIER)).isEqualTo(400);
        assertThat(statut(get(CONSOLE + "/referentials/Motif Revocation"), OFFICIER)).isEqualTo(400);
        assertThat(statut(get(CONSOLE + "/journal?du=10-03-2027"), OFFICIER)).isEqualTo(400);
        assertThat(statut(get(CONSOLE + "/revocations/pas-un-uuid"), OFFICIER)).isEqualTo(400);
        assertThat(statut(incident("{\"cause\":\"Derive\",\"description\":\"x\"}"), OFFICIER)).as("cause hors forme d'un code").isEqualTo(400);
        assertThat(statut(incident("{\"cause\":\"derive-horloge\",\"description\":\" \"}"), OFFICIER)).as("constat vide").isEqualTo(400);
        assertThat(statut(incident("{\"cause\":\"derive-horloge\",\"description\":\"xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx\"}"), OFFICIER)).as("constat borné").isEqualTo(400);
        assertThat(statut(incident("{\"cause\":\"derive-horloge\",\"site\":\"Site B\",\"description\":\"x\"}"), OFFICIER)).isEqualTo(400);
        assertThat(statut(incident("{\"cause\":\"derive-horloge\",\"autorite\":\"\",\"description\":\"x\"}"), OFFICIER))
                .as("une autorité vide n'est pas un code").isEqualTo(400);
    }
}
