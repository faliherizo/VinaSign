package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/** Incidents de sécurité (VS-206) : OuvrirIncident, ConsulterIncidents, par le connecteur interne en mTLS. */
public class EtapesIncident {

    private static final String INCIDENTS = "/interne/v1/incidents";

    @Autowired
    JdbcTemplate jdbc;

    @Value("${local.server.port}")
    int portInterne;

    private final String suffixe = UUID.randomUUID().toString().substring(0, 8);
    private final Map<String, String> identifiants = new HashMap<>();
    private Reponse reponse;

    private String identifiant(String personne) {
        return identifiants.computeIfAbsent(personne, p -> p + "-" + suffixe);
    }

    @Etantdonné("l'officier de sécurité {string} et l'auditeur {string}")
    public void personnel(String officier, String auditeur) {
        jdbc.update("insert into habilitation_operateur (operateur, role) values (?, 'officier-securite'), (?, 'auditeur')",
                identifiant(officier), identifiant(auditeur));
    }

    @Quand("{string} ouvre un incident de cause {string} sur le site {string} : {string}")
    public void ouvrir(String personne, String cause, String site, String constat) throws Exception {
        reponse = new EnregistrementDEssai(portInterne).poster(INCIDENTS,
                Map.of("cause", cause, "site", site, "description", constat, "declarant", identifiant(personne)));
    }

    @Alors("l'incident est ouvert et indique la section {string} du plan de compromission")
    public void ouvertAvecProcedure(String section) {
        assertThat(reponse.statut()).isEqualTo(201);
        assertThat(reponse.corps().path("procedure").path("section").asString()).isEqualTo(section);
        assertThat(reponse.corps().path("procedure").path("adresse").asString()).endsWith("#procedure-" + section.replace('.', '-'));
    }

    @Alors("l'incident est ouvert sans procédure de compromission")
    public void ouvertSansProcedure() {
        assertThat(reponse.statut()).isEqualTo(201);
        JsonNode procedure = reponse.corps().path("procedure");
        assertThat(procedure.isMissingNode() || procedure.isNull()).isTrue();
    }

    @Alors("le journal consigne {string} par {string} sans le constat")
    public void journal(String operation, String personne) {
        Map<String, Object> entree = jdbc.queryForMap("select operation, acteur, details from journal_operation where objet = ?",
                "incident:" + reponse.corps().path("id").asString());
        assertThat(entree.get("operation")).isEqualTo(operation);
        assertThat(entree.get("acteur")).isEqualTo("personnel:" + identifiant(personne));
        assertThat((String) entree.get("details")).doesNotContain("exposée");
    }

    @Alors("l'incident figure parmi les incidents ouverts")
    public void parmiLesOuverts() throws Exception {
        String id = reponse.corps().path("id").asString();
        assertThat(new EnregistrementDEssai(portInterne).lire(INCIDENTS).corps().findValuesAsString("id")).contains(id);
    }

    @Alors("l'ouverture est refusée avec le statut {int} et le code {string}")
    public void refusee(int statut, String code) {
        assertThat(reponse.statut()).isEqualTo(statut);
        assertThat(reponse.texte("code")).isEqualTo(code);
    }

    @Alors("le refus ne recopie pas {string}")
    public void sansRecopie(String extrait) {
        assertThat(reponse.texte("erreur")).doesNotContain(extrait);
    }
}
