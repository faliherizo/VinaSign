package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.support.ApplicationsDeTest.Application;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Réinitialisation du bac à sable : la plateforme des scénarios est déployée comme un bac à sable ; l'environnement de
 * l'application est un code du référentiel environnement-application, réinitialisable ou non selon son attribut.
 */
public class EtapesAccesBacASable {

    /** La plateforme des scénarios est un bac à sable : la réinitialisation y est une faculté offerte. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Plateforme {

        @Bean
        DynamicPropertyRegistrar bddPlateformeBacASable() {
            return r -> r.add("vinasign.environnement", () -> "bac-a-sable");
        }
    }

    @Autowired
    Api api;

    @Autowired
    EtapesSession session;

    private UUID organisationInitiale;
    private UUID nouvelle;
    private String enveloppe;

    private String environnement(boolean reinitialisable) throws Exception {
        return session.codeOu("environnement-application",
                v -> String.valueOf(reinitialisable).equals(v.path("attributs").path("reinitialisable").asString("false")));
    }

    private void placer(boolean reinitialisable) throws Exception {
        session.base().update("UPDATE application_cliente SET environnement = ? WHERE client_id = ?", environnement(reinitialisable),
                session.application().clientId());
    }

    @Etantdonné("l'application d'envoi est d'un environnement réinitialisable")
    public void reinitialisable() throws Exception {
        placer(true);
        organisationInitiale = session.application().organisation();
    }

    @Etantdonné("l'application d'envoi est d'un environnement non réinitialisable")
    public void nonReinitialisable() throws Exception {
        placer(false);
    }

    @Etantdonné("l'application d'envoi a créé une enveloppe")
    public void enveloppeCreee() throws Exception {
        MockHttpServletResponse r = session.appel(post("/api/v1/envelopes"), Map.of("externalReference", "BAS-" + UUID.randomUUID(),
                "mode", session.code("mode-enveloppe", "empreinte"), "expiresAt", Instant.now().plusSeconds(86400).toString()));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(201);
        enveloppe = api.corps().get("id").asString();
    }

    @Quand("l'application d'envoi réinitialise son bac à sable")
    public void reinitialiser() throws Exception {
        MockHttpServletResponse r = session.appel(post("/api/v1/sandbox/reset"), null);
        if (r.getStatus() == 200) {
            nouvelle = UUID.fromString(api.corps().get("organisation").asString());
        }
    }

    @Quand("un administrateur d'organisation au portail tente de réinitialiser le bac à sable")
    public void parUtilisateur() throws Exception {
        UUID org = session.application().organisation();
        api.executer(post("/api/v1/sandbox/reset").with(jwt().jwt(j -> j.subject("admin-" + org).claim("org", org.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"))));
    }

    @Alors("l'application d'envoi est rattachée à une nouvelle organisation, au même plan")
    public void nouvelleOrganisation() {
        assertThat(nouvelle).isNotEqualTo(organisationInitiale);
        assertThat(session.base().queryForObject("SELECT tenant_id::text FROM application_cliente WHERE client_id = ?", String.class,
                session.application().clientId())).isEqualTo(nouvelle.toString());
        String plan = "SELECT plan FROM organisation WHERE id = ?";
        assertThat(session.base().queryForObject(plan, String.class, nouvelle))
                .isEqualTo(session.base().queryForObject(plan, String.class, organisationInitiale));
    }

    @Alors("l'ancienne enveloppe n'est plus visible de l'application, mais rien n'est effacé")
    public void plusVisible() throws Exception {
        Application a = session.application();
        Application rattachee = new Application(a.clientId(), nouvelle, a.cle());
        assertThat(api.executer(get("/api/v1/envelopes/" + enveloppe).with(session.jetonApplication(rattachee, session.portees()))).getStatus())
                .isEqualTo(404);
        assertThat(session.base().queryForObject("SELECT count(*) FROM enveloppe WHERE id = ?::uuid", Integer.class, enveloppe)).isEqualTo(1);
    }
}
