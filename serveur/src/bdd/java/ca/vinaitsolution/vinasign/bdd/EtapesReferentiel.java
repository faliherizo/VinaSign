package ca.vinaitsolution.vinasign.bdd;

import static ca.vinaitsolution.vinasign.support.Fabrique.codeUnique;
import static ca.vinaitsolution.vinasign.support.Fabrique.type;
import static ca.vinaitsolution.vinasign.support.Fabrique.valeur;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import ca.vinaitsolution.vinasign.support.ReferentielsSql;
import tools.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

public class EtapesReferentiel {

    @Autowired
    Api api;

    @Autowired
    ReferentielsSql sql;

    /** Code réel du référentiel créé par le scénario : unique, pour ne jamais dépendre des autres scénarios. */
    private String code;

    @Quand("on liste les référentiels")
    public void lister() throws Exception {
        api.executer(get("/api/v1/referentiels"));
    }

    @Alors("chaque référentiel annoncé est consultable avec autant de valeurs libellées qu'annoncé")
    public void chaqueReferentielConsultable() throws Exception {
        JsonNode liste = api.corps();
        assertThat(liste.size()).isPositive();
        for (JsonNode resume : liste) {
            api.executer(get("/api/v1/referentiels/" + resume.get("code").asString()));
            JsonNode valeurs = api.corps().get("valeurs");
            assertThat(valeurs.size()).as(resume.get("code").asString()).isEqualTo(resume.get("nombreValeurs").asInt()).isPositive();
            valeurs.forEach(v -> assertThat(v.get("libelle").asString()).isNotBlank());
        }
    }

    @Etantdonné("un référentiel {string} avec la valeur {string} au rang {int}")
    public void referentiel(String prefixe, String valeurCode, int rang) {
        code = codeUnique(prefixe);
        sql.enregistrer(type(code, valeur(valeurCode, rang, true)));
    }

    @Quand("la valeur {string} est ajoutée en base au rang {int}")
    public void ajouter(String valeurCode, int rang) {
        sql.ajouterValeur(code, valeur(valeurCode, rang, true));
    }

    @Quand("la valeur {string} est retirée de la base")
    public void retirer(String valeurCode) {
        sql.retirerValeur(code, valeurCode);
    }

    private List<String> codesListes() throws Exception {
        api.executer(get("/api/v1/referentiels/" + code));
        List<String> codes = new ArrayList<>();
        api.corps().get("valeurs").forEach(v -> codes.add(v.get("code").asString()));
        return codes;
    }

    @Alors("le référentiel liste {string} puis {string}")
    public void listeDans(String premier, String second) throws Exception {
        assertThat(codesListes()).containsExactly(premier, second);
    }

    @Alors("le référentiel liste seulement {string}")
    public void listeSeulement(String seul) throws Exception {
        assertThat(codesListes()).containsExactly(seul);
    }

    @Quand("on consulte ce référentiel avec la langue {string} et l'en-tête Accept-Language {string}")
    public void consulterEnLangue(String parametre, String entete) throws Exception {
        MockHttpServletRequestBuilder requete = get("/api/v1/referentiels/" + code).header("Accept-Language", entete);
        if (!parametre.isBlank()) {
            requete = requete.param("langue", parametre);
        }
        api.executer(requete);
    }

    @Alors("le libellé du référentiel commence par {string}")
    public void libelle(String prefixe) throws Exception {
        assertThat(api.corps().get("libelle").asString()).isEqualTo(prefixe + " " + code);
    }

    @Quand("on consulte le référentiel {string}")
    public void consulter(String inconnu) throws Exception {
        api.executer(get("/api/v1/referentiels/" + inconnu));
    }
}
