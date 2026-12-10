package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ca.vinaitsolution.vinasign.confiance.application.port.DecisionsEnregistrement.MotifRefus;
import ca.vinaitsolution.vinasign.confiance.domain.DecisionCachetRefusee;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** VS-172 — décisions transmises à l'autorité d'enregistrement, et ses refus traduits en erreurs métier. */
class DecisionsEnregistrementHttpTest {

    private static final UUID DEMANDE = UUID.fromString("7d1c3c2e-6a1b-4f0e-9a51-1f2b3c4d5e6f");
    private static final String BASE = "https://confiance/interne/v1/enregistrement";

    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://confiance");
    private final MockRestServiceServer serveur = MockRestServiceServer.bindTo(builder).build();
    private final AutoriteEnregistrementHttp http = new AutoriteEnregistrementHttp(builder.build(), new AutoriteEnregistrementHttp.Profil("s", "p"));

    @Test
    void l_approbation_et_le_refus_transmettent_l_operateur_sous_sa_forme_opaque() {
        serveur.expect(requestTo(BASE + "/demandes/" + DEMANDE + "/approbation")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"approbateur\":\"" + AutoriteEnregistrementHttp.operateur("Opératrice@vina") + "\"}", org.springframework.test.json.JsonCompareMode.STRICT))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/demandes/" + DEMANDE + "/refus")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"approbateur\":\"operateur-2\",\"motif\":\"documents-incomplets\"}", org.springframework.test.json.JsonCompareMode.STRICT))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        http.approuver(DEMANDE, "Opératrice@vina");
        http.refuser(DEMANDE, "operateur-2", "documents-incomplets");
        serveur.verify();
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({"BAD_REQUEST, motif-refus-inconnu", "UNPROCESSABLE_CONTENT, motif-refus-inconnu", "FORBIDDEN, approbateur-non-distinct",
            "NOT_FOUND, cachet-sans-demande-en-attente", "CONFLICT, demande-deja-decidee"})
    void un_refus_de_l_autorite_devient_une_erreur_metier(HttpStatus statut, String type) {
        serveur.expect(requestTo(BASE + "/demandes/" + DEMANDE + "/approbation")).andRespond(withStatus(statut));
        assertThat(assertThrows(DecisionCachetRefusee.class, () -> http.approuver(DEMANDE, "operateur-2")).type()).isEqualTo(type);
    }

    @Test
    void une_autre_erreur_du_client_reste_telle_quelle() {
        serveur.expect(requestTo(BASE + "/demandes/" + DEMANDE + "/refus")).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThrows(HttpClientErrorException.Unauthorized.class, () -> http.refuser(DEMANDE, "operateur-2", "x"));
    }

    @Test
    void les_motifs_viennent_de_l_autorite_et_une_reponse_vide_n_en_donne_aucun() {
        serveur.expect(requestTo(BASE + "/motifs-refus")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[{\"code\":\"identite-non-verifiee\",\"libelles\":{\"fr\":\"Identité non vérifiée\"},\"ordre\":1}]",
                        MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/motifs-refus")).andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        assertThat(http.motifs()).containsExactly(new MotifRefus("identite-non-verifiee", Map.of("fr", "Identité non vérifiée"), 1));
        assertThat(http.motifs()).isEqualTo(List.of());
    }
}
