package ca.vinaitsolution.vinasign.servicesconfiance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;

/**
 * VS-151 : deux connecteurs. Interne : mTLS, et seul un client nommé dans la configuration passe. Public : HTTP, seules
 * les routes publiques répondent. Base réelle (PostgreSQL), schéma propre.
 */
class ExpositionTest extends ServiceEssai {

    @Autowired
    ConnecteurPublic connecteurPublic;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void le_client_autorise_est_reconnu_par_son_certificat() throws Exception {
        HttpResponse<String> reponse = interne(CERTIFICATS.client(CERTIFICATS.autorise), "/interne/v1/appelant");
        assertThat(reponse.statusCode()).isEqualTo(200);
        assertThat(reponse.body()).contains("\"client\":\"" + CertificatsDEssai.CLIENT_AUTORISE + "\"");
    }

    @Test
    void un_client_signe_par_l_ac_mais_absent_de_la_liste_est_refuse() throws Exception {
        assertThat(interne(CERTIFICATS.client(CERTIFICATS.nonAutorise), "/interne/v1/appelant").statusCode()).isEqualTo(403);
    }

    @Test
    void sans_certificat_client_la_poignee_de_main_tls_echoue() {
        assertThatThrownBy(() -> interne(CERTIFICATS.client(null), "/interne/v1/appelant")).isInstanceOf(IOException.class);
    }

    @Test
    void un_certificat_d_une_ac_etrangere_est_refuse_meme_avec_un_nom_autorise() {
        assertThatThrownBy(() -> interne(CERTIFICATS.client(CERTIFICATS.etranger), "/interne/v1/appelant")).isInstanceOf(IOException.class);
    }

    @Test
    void le_connecteur_public_sert_les_routes_publiques_sans_authentification() throws Exception {
        HttpResponse<String> reponse = public_("/sante");
        assertThat(reponse.statusCode()).isEqualTo(200);
        assertThat(reponse.body()).contains("disponible");
    }

    @Test
    void le_connecteur_public_cache_les_routes_internes() throws Exception {
        assertThat(public_("/interne/v1/appelant").statusCode()).isEqualTo(404);
        assertThat(public_("/inexistante").statusCode()).isEqualTo(404);
    }

    @Test
    void les_routes_de_la_console_ne_sont_jamais_servies_par_le_connecteur_public() throws Exception {
        for (String route : List.of("/interne/v1/referentiels/motif-revocation", "/interne/v1/supervision", "/interne/v1/certificats/zz",
                "/interne/v1/controle/operations?etat=proposee", "/interne/v1/journal/entrees", "/interne/v1/journal/verification")) {
            assertThat(public_(route).statusCode()).as(route).isEqualTo(404);
            assertThat(interne(CERTIFICATS.client(CERTIFICATS.autorise), route).statusCode()).as(route).isNotEqualTo(404);
        }
    }

    @Test
    void une_route_publique_reste_joignable_par_le_connecteur_interne() throws Exception {
        assertThat(interne(CERTIFICATS.client(CERTIFICATS.autorise), "/sante").statusCode()).isEqualTo(200);
    }

    @Test
    void liquibase_ecrit_dans_le_schema_propre_du_service() {
        Integer tables = jdbc.queryForObject("select count(*) from information_schema.tables "
                + "where table_schema = 'confiance' and table_name = 'databasechangelog'", Integer.class);
        assertThat(tables).isEqualTo(1);
        assertThat(jdbc.queryForObject("select obj_description('confiance'::regnamespace)", String.class))
                .contains("Services de confiance");
    }

    @Test
    void la_barre_oblique_codee_n_est_acceptee_que_par_le_connecteur_public() throws Exception {
        assertThat(interne(CERTIFICATS.client(CERTIFICATS.autorise), "/interne/v1/journal%2Fverification").statusCode())
                .as("connecteur mTLS : Tomcat refuse %2F").isEqualTo(400);
        assertThat(public_("/interne%2Fv1/appelant").statusCode()).as("public : décodée, puis route interne cachée").isEqualTo(404);
    }

    private HttpResponse<String> public_(String chemin) throws Exception {
        return HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + connecteurPublic.port() + chemin)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
