package ca.vinaitsolution.vinasign.confiance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * VS-172 — demandes de cachet du portail, sans les services de confiance (configuration par défaut) : la route existe,
 * réservée à l'opérateur d'enregistrement, et répond « introuvable » avec un type stable. Le parcours complet, services
 * actifs, est dans le scénario BDD {@code confiance/01-cachet-organisation}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDeTest.class)
class DemandesCachetApiTest {

    private static final String DEMANDES = "/api/v1/platform/seal-requests";
    private static final JwtRequestPostProcessor OPERATEUR = jwt().jwt(j -> j.subject("operateur-1"))
            .authorities(new SimpleGrantedAuthority("ROLE_operateur-enregistrement"));
    private static final JwtRequestPostProcessor ADMINISTRATEUR_PLATEFORME = jwt().jwt(j -> j.subject("exploitation"))
            .authorities(new SimpleGrantedAuthority("ROLE_administrateur-plateforme"));

    @Autowired MockMvc mvc;

    private MockHttpServletResponse executer(MockHttpServletRequestBuilder requete) throws Exception {
        return mvc.perform(requete).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder refus(String motif) {
        return post(DEMANDES + "/" + UUID.randomUUID() + "/refusal").contentType(MediaType.APPLICATION_JSON).content("{\"motif\":\"" + motif + "\"}");
    }

    @Test
    void seul_l_operateur_d_enregistrement_y_accede() throws Exception {
        assertThat(executer(get(DEMANDES)).getStatus()).isEqualTo(401);
        assertThat(executer(get(DEMANDES).with(ADMINISTRATEUR_PLATEFORME)).getStatus()).as("le validateur n'est pas opérateur").isEqualTo(403);
        assertThat(executer(post(DEMANDES + "/" + UUID.randomUUID() + "/approval").with(ADMINISTRATEUR_PLATEFORME)).getStatus()).isEqualTo(403);
    }

    @Test
    void sans_services_de_confiance_chaque_route_repond_introuvable_avec_son_type() throws Exception {
        for (MockHttpServletRequestBuilder requete : new MockHttpServletRequestBuilder[] {get(DEMANDES), get(DEMANDES + "/refusal-reasons"),
                post(DEMANDES + "/" + UUID.randomUUID() + "/approval"), refus("documents-incomplets")}) {
            MockHttpServletResponse r = executer(requete.with(OPERATEUR));
            assertThat(r.getStatus()).isEqualTo(404);
            assertThat(r.getContentAsString(StandardCharsets.UTF_8)).contains("cachets-organisation-inactifs");
        }
    }

    @Test
    void un_motif_hors_de_la_forme_d_un_code_est_refuse_avant_tout_appel() throws Exception {
        assertThat(executer(refus("").with(OPERATEUR)).getStatus()).isEqualTo(400);
        assertThat(executer(refus("Motif Libre").with(OPERATEUR)).getStatus()).isEqualTo(400);
    }
}
