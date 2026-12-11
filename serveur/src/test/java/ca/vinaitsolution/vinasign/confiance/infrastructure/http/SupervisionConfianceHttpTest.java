package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** VS-164 — chaque site est lu ; un site muet ou en erreur est rendu injoignable sans empêcher la lecture des autres. */
class SupervisionConfianceHttpTest {

    private static final Instant LE = Instant.parse("2027-03-10T10:42:07Z");
    private static final String SITE_A = """
            {"site":"confiance-a","le":"2027-03-10T10:42:00Z",
             "horodatage":{"etat":"emet","decalageMs":0.38,"borneErreurMs":1.2,"toleranceMs":100.0,"synchronisee":true,"sourcesRetenues":3,
               "sourcesTotal":3,"dernierReleve":"2027-03-10T10:41:58Z","horsToleranceDepuis":null,"p95Ms":41.0,"demandesFenetre":1200,"fenetre":"PT1H"},
             "sources":[{"nom":"time.nrc.ca","protocole":"NTS","ecartMs":0.21,"etat":"retenue"}],
             "statut":{"etat":"sain","sondes":[{"autorite":"signatures","service":"ocsp","etat":"sain","prochaineMiseAJour":null,"le":"2027-03-10T10:41:51Z"}]},
             "crl":[{"autorite":"signatures","numero":1284,"publieeLe":"2027-03-10T05:00:00Z","prochaine":"2027-03-10T15:52:00Z"}],
             "autorites":[{"code":"racine","sujet":"CN=Racine VinaSign","emplacementCle":"Hors ligne (coffre)","fin":"2046-12-18T00:00:00Z",
               "usageJusquau":null,"etat":"hors-ligne"}]}""";

    private RestClient client(String url, String reponse) {
        RestClient.Builder b = RestClient.builder().baseUrl(url);
        MockRestServiceServer s = MockRestServiceServer.bindTo(b).build();
        var attente = s.expect(requestTo(url + "/interne/v1/supervision"));
        if (reponse == null) {
            attente.andRespond(withServerError());
        } else {
            attente.andRespond(withSuccess(reponse, MediaType.APPLICATION_JSON));
        }
        return b.build();
    }

    @Test
    void chaque_site_est_lu_dans_l_ordre_et_un_site_en_erreur_ou_muet_est_injoignable() {
        Map<String, RestClient> sites = new LinkedHashMap<>();
        sites.put("a", client("https://a", SITE_A));
        sites.put("b", client("https://b", null));
        sites.put("c", client("https://c", ""));
        List<SupervisionSite> etats = new SupervisionConfianceHttp(sites, Clock.fixed(LE, ZoneOffset.UTC)).sites();

        assertThat(etats).extracting(SupervisionSite::site).containsExactly("a", "b", "c");
        SupervisionSite a = etats.getFirst();
        assertThat(a.joignable()).isTrue();
        assertThat(a.horodatage().decalageMs()).isEqualTo(0.38);
        assertThat(a.horodatage().horsToleranceDepuis()).isNull();
        assertThat(a.sources()).singleElement().satisfies(s -> assertThat(s.protocole()).isEqualTo("NTS"));
        assertThat(a.statut().sondes()).hasSize(1);
        assertThat(a.crl().getFirst().numero()).isEqualTo(1284L);
        assertThat(a.autorites().getFirst().emplacementCle()).isEqualTo("Hors ligne (coffre)");
        assertThat(etats.subList(1, 3)).allSatisfy(s -> {
            assertThat(s.joignable()).isFalse();
            assertThat(s.le()).isEqualTo(LE);
        });
    }
}
