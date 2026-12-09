package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import ca.vinaitsolution.vinasign.support.ReferentielsSql;
import com.fasterxml.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.liquibase.LiquibaseDataSource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

/**
 * Fournisseur de confiance par organisation et juridiction (VS-157) : choisi par l'administrateur de l'organisation au
 * travers de l'API, parmi les valeurs du référentiel ; les fournisseurs d'essai sont propres à l'organisation du scénario.
 */
public class EtapesFournisseurConfiance {

    @Autowired
    Api api;

    @Autowired
    com.fasterxml.jackson.databind.ObjectMapper json;

    @Autowired
    EtapesSignature signature;

    @Autowired
    ReferentielsSql referentiels;

    @Autowired
    @LiquibaseDataSource
    DataSource proprietaire;

    private String fournisseur;

    private static JwtRequestPostProcessor administrateur(UUID organisation) {
        return jwt().jwt(j -> j.subject("admin-" + organisation).claim("org", organisation.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"));
    }

    private List<String> juridictionsActives() throws Exception {
        List<String> codes = new ArrayList<>();
        api.json().readTree(api.mvc().perform(get("/api/v1/referentiels/juridiction")).andReturn().getResponse().getContentAsString())
                .get("valeurs").forEach(v -> codes.add(v.get("code").asText()));
        return codes;
    }

    @Quand("l'administrateur de l'organisation de {string} consulte ses fournisseurs de confiance")
    public void consulter(String nom) throws Exception {
        api.executer(get("/api/v1/trust-providers").with(administrateur(signature.organisation(nom))));
    }

    @Alors("chaque juridiction active du référentiel est servie par {string}, fournisseur par défaut")
    public void parDefaut(String code) throws Exception {
        JsonNode vues = api.corps();
        List<String> juridictions = new ArrayList<>();
        vues.forEach(v -> {
            juridictions.add(v.get("juridiction").asText());
            assertThat(v.get("fournisseur").asText()).isEqualTo(code);
            assertThat(v.get("choisi").asBoolean()).isFalse();
        });
        assertThat(juridictions).isEqualTo(juridictionsActives());
    }

    @Etantdonné("un fournisseur de confiance propre à l'organisation de {string}, servi par l'adaptateur {string}, pour le Québec")
    public void fournisseurPropre(String nom, String adaptateur) {
        fournisseur = "essai-" + UUID.randomUUID().toString().substring(0, 8);
        referentiels.ajouterValeurOrganisation("fournisseur-confiance", signature.organisation(nom), new ValeurReferentiel(
                new CodeReferentiel(fournisseur), Libelles.de(Map.of("fr", "Fournisseur d'essai", "en", "Test provider")), 90,
                Map.of("adaptateur", adaptateur, "juridictions", "ca-qc"), true));
    }

    @Quand("l'administrateur de l'organisation de {string} le choisit pour la juridiction {string}")
    public void choisir(String nom, String juridiction) throws Exception {
        api.executer(put("/api/v1/trust-providers/" + juridiction).with(administrateur(signature.organisation(nom)))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("fournisseur", fournisseur))));
    }

    @Alors("ce fournisseur est le fournisseur choisi de {string} pour la juridiction {string}")
    public void choisi(String nom, String juridiction) throws Exception {
        consulter(nom);
        JsonNode vue = null;
        for (JsonNode v : api.corps()) {
            if (v.get("juridiction").asText().equals(juridiction)) {
                vue = v;
            }
        }
        assertThat(vue).isNotNull();
        assertThat(vue.get("fournisseur").asText()).isEqualTo(fournisseur);
        assertThat(vue.get("choisi").asBoolean()).isTrue();
    }

    @Alors("le choix est consigné au journal d'audit de l'organisation de {string}")
    public void consigne(String nom) {
        assertThat(new JdbcTemplate(proprietaire).queryForObject("SELECT count(*) FROM journal_audit WHERE tenant_id = ? "
                + "AND action = 'fournisseur-confiance-choisi' AND cible LIKE ?", Integer.class, signature.organisation(nom), "%:" + fournisseur))
                .isEqualTo(1);
    }
}
