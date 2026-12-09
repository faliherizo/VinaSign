package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;
import ca.vinaitsolution.vinasign.servicesconfiance.exploitation.application.SonderStatut;
import ca.vinaitsolution.vinasign.servicesconfiance.exploitation.domain.PolitiqueSondes;
import ca.vinaitsolution.vinasign.servicesconfiance.exploitation.infrastructure.AlertesStatutConsignees;
import ca.vinaitsolution.vinasign.servicesconfiance.exploitation.infrastructure.SondeStatutHttp;
import ca.vinaitsolution.vinasign.servicesconfiance.exploitation.infrastructure.SondesConfiguration;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure.StatutProprietes;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Quand;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Sondes du statut (VS-182) passées par le scénario sur le service réel, par son connecteur public : la tâche planifiée
 * ne passe jamais pendant les essais.
 */
public class EtapesSondes {

    @Autowired
    ConnecteurPublic connecteurPublic;

    @Autowired
    StatutProprietes statut;

    @Autowired
    ConsignerOperation consigner;

    @Autowired
    JdbcTemplate jdbc;

    private List<SonderStatut.Bilan> bilans;

    @Quand("les sondes du statut passent avec un préavis de {int} {word}")
    public void passer(int quantite, String unite) {
        Duration preavis = unite.startsWith("jour") ? Duration.ofDays(quantite) : Duration.ofMinutes(quantite);
        Map<String, SondeStatutHttp.Chaine> chaines = SondesConfiguration.chaines(statut);
        bilans = new SonderStatut(List.copyOf(chaines.keySet()), new SondeStatutHttp(URI.create("http://localhost:" + connecteurPublic.port()),
                chaines, Duration.ofSeconds(5), Clock.systemUTC()), new PolitiqueSondes(preavis), new AlertesStatutConsignees(consigner),
                Clock.systemUTC()).executer();
    }

    private SonderStatut.Bilan bilan(String service, String autorite) {
        return bilans.stream().filter(b -> b.observation().autorite().equals(autorite) && b.observation().service().code().equals(service))
                .findFirst().orElseThrow();
    }

    @Alors("la sonde {string} de l'AC {string} est {string}")
    public void etat(String service, String autorite, String etat) {
        assertThat(bilan(service, autorite).etat().code()).isEqualTo(etat);
    }

    @Alors("la sonde {string} de l'AC {string} est {string}, pour la cause {string}")
    public void echec(String service, String autorite, String etat, String cause) {
        etat(service, autorite, etat);
        assertThat(bilan(service, autorite).observation().echec()).contains(cause);
    }

    private String derniere(String objet) {
        return jdbc.queryForObject("select details from journal_operation where operation = 'statut-sonde-alerte' and objet = ? "
                + "order by rang desc limit 1", String.class, objet);
    }

    @Alors("une alerte de sonde est consignée au journal pour {string}")
    public void alerte(String objet) {
        assertThat(derniere(objet)).contains("etat=");
    }

    @Alors("une alerte de sonde est consignée au journal pour {string}, avec la prochaine mise à jour annoncée")
    public void alerteAvecEcheance(String objet) {
        String service = objet.substring(objet.lastIndexOf('.') + 1);
        String autorite = objet.substring("statut:".length(), objet.lastIndexOf('.'));
        assertThat(derniere(objet)).contains("prochaineMiseAJour=" + bilan(service, autorite).observation().prochaineMiseAJour().orElseThrow());
    }
}
