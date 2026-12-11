package ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Un état incompatible imprévu (journal saturé) rend 409 « conflit » sans recopier un message interne. */
class IncidentControleurTest {

    @Test
    void un_conflit_imprevu_ne_recopie_pas_son_message() {
        var reponse = new IncidentControleur(null, null).conflit(new IllegalStateException("Journal de confiance saturé : rang 42"));
        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Map<String, String> corps = reponse.getBody();
        assertThat(corps).containsEntry("code", "conflit");
        assertThat(corps.get("erreur")).isNotBlank().doesNotContain("42").doesNotContain("saturé");
    }
}
