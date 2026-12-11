package ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Un état incompatible imprévu rend 409 « conflit » sans recopier un message qui pourrait nommer un élément interne. */
class OperationControleurTest {

    @Test
    void un_conflit_imprevu_ne_recopie_pas_son_message() {
        var reponse = new OperationControleur(null).conflit(new IllegalStateException("table journal_operation : rang 42 déjà pris"));
        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Map<String, String> corps = reponse.getBody();
        assertThat(corps).containsEntry("code", "conflit");
        assertThat(corps.get("erreur")).isNotBlank().doesNotContain("journal_operation").doesNotContain("42");
    }
}
