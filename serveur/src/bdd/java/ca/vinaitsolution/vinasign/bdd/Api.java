package ca.vinaitsolution.vinasign.bdd;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.spring.ScenarioScope;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Appels à l'API et dernière réponse du scénario, partagés par les classes d'étapes (une instance par scénario). */
@Component
@ScenarioScope
public class Api {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    private MockHttpServletResponse reponse;

    public MockHttpServletResponse executer(MockHttpServletRequestBuilder requete) throws Exception {
        reponse = mvc.perform(requete).andReturn().getResponse();
        return reponse;
    }

    /** Accesseurs : Api est un mandataire de portée scénario, ses champs lus de l'extérieur seraient nuls. */
    public ObjectMapper json() {
        return json;
    }

    public MockMvc mvc() {
        return mvc;
    }

    public MockHttpServletResponse reponse() {
        return reponse;
    }

    public JsonNode corps() throws Exception {
        return json.readTree(reponse.getContentAsString(StandardCharsets.UTF_8));
    }
}
