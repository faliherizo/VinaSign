package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.fr.Alors;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Autowired;

public class EtapesCommunes {

    @Autowired
    Api api;

    @Alors("la réponse a le statut {int}")
    public void statut(int attendu) throws Exception {
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString(StandardCharsets.UTF_8)).isEqualTo(attendu);
    }
}
