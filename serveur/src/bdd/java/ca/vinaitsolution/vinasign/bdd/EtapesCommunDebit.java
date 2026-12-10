package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest.Application;
import ca.vinaitsolution.vinasign.support.Fabrique;
import ca.vinaitsolution.vinasign.support.ReferentielsSql;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Limitation du débit par le plan de l'organisation : un plan propre à l'organisation est ajouté au référentiel avec son
 * débit par minute, comme le ferait l'administration ; chaque application a son propre seau.
 */
public class EtapesCommunDebit {

    @Autowired
    Api api;

    @Autowired
    EtapesSession session;

    @Autowired
    ReferentielsSql referentiels;

    @Autowired
    MeterRegistry metriques;

    private int debit;
    private int acceptees;
    private MockHttpServletResponse derniere;

    private void auPlan(Application a, int parMinute) {
        String plan = Fabrique.codeUnique("plan-bdd");
        referentiels.ajouterValeurOrganisation("plan", a.organisation(), new ValeurReferentiel(new CodeReferentiel(plan),
                Libelles.de(Map.of("fr", "Plan d'essai", "en", "Trial plan")), 99, Map.of("requetesParMinute", String.valueOf(parMinute)), true));
        session.base().update("UPDATE organisation SET plan = ? WHERE id = ?", plan, a.organisation());
    }

    @Etantdonné("l'organisation de l'application d'envoi a un plan de {int} requêtes par minute")
    public void plan(int parMinute) {
        debit = parMinute;
        auPlan(session.application(), parMinute);
    }

    private MockHttpServletResponse appeler(Application a) throws Exception {
        return api.executer(get("/api/v1/jeton").with(session.jetonApplication(a, session.portees())));
    }

    @Quand("l'application d'envoi épuise le débit de son plan")
    public void epuiser() throws Exception {
        acceptees = 0;
        for (int i = 0; i < debit; i++) {
            if (appeler(session.application()).getStatus() == 200) {
                acceptees++;
            }
        }
    }

    @Alors("toutes ses requêtes ont été acceptées")
    public void toutesAcceptees() {
        assertThat(acceptees).isEqualTo(debit);
    }

    @Alors("sa requête suivante est refusée, avec le délai d'attente d'un jeton du seau")
    public void suivanteRefusee() throws Exception {
        derniere = appeler(session.application());
        assertThat(derniere.getStatus()).isEqualTo(429);
        assertThat(Integer.parseInt(derniere.getHeader("Retry-After"))).isEqualTo(60 / debit);
        assertThat(api.corps().get("type").asString()).endsWith("/trop-de-requetes");
    }

    @Alors("les requêtes acceptées et limitées de l'application d'envoi sont comptées")
    public void comptees() {
        String client = session.application().clientId();
        assertThat(metriques.counter("vinasign.api.requetes", "application", client, "issue", "acceptee").count()).isEqualTo(debit);
        assertThat(metriques.counter("vinasign.api.requetes", "application", client, "issue", "limitee").count()).isEqualTo(1);
    }

    @Alors("une autre application de la même organisation garde son propre seau")
    public void autreSeau() throws Exception {
        Application voisine = session.applications.enregistrer(session.application().organisation(), session.portees().toArray(String[]::new));
        assertThat(appeler(voisine).getStatus()).isEqualTo(200);
    }
}
