package ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.bouncycastle.cert.ocsp.OCSPResp;
import org.bouncycastle.cert.ocsp.OCSPRespBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;

/** Bornes HTTP du répondeur : tout ce qui n'est pas refusé par la taille reçoit une réponse du protocole. */
class OcspIntegreTest extends ServiceEssai {

    @Autowired
    ConnecteurPublic connecteurPublic;

    private HttpResponse<byte[]> envoyer(HttpRequest.Builder requete) throws Exception {
        return HttpClient.newHttpClient().send(requete.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private URI uri(String chemin) {
        return URI.create("http://localhost:" + connecteurPublic.port() + chemin);
    }

    private HttpResponse<byte[]> poster(byte[] corps, String type) throws Exception {
        return envoyer(HttpRequest.newBuilder(uri("/ocsp")).header("Content-Type", type)
                .POST(HttpRequest.BodyPublishers.ofByteArray(corps)));
    }

    @Test
    void une_demande_au_dela_de_la_taille_maximale_est_refusee_413_a_la_limite_elle_est_lue() throws Exception {
        assertThat(poster(new byte[4097], OcspControleur.DEMANDE).statusCode()).isEqualTo(413);
        HttpResponse<byte[]> limite = poster(new byte[4096], OcspControleur.DEMANDE);
        assertThat(limite.statusCode()).isEqualTo(200);
        assertThat(new OCSPResp(limite.body()).getStatus()).isEqualTo(OCSPRespBuilder.MALFORMED_REQUEST);
    }

    @Test
    void un_autre_type_de_contenu_est_refuse_415() throws Exception {
        assertThat(poster(new byte[10], "application/octet-stream").statusCode()).isEqualTo(415);
    }

    @Test
    void par_get_un_chemin_trop_long_est_refuse_414_et_un_chemin_hors_base64_est_une_demande_malformee() throws Exception {
        assertThat(envoyer(HttpRequest.newBuilder(uri("/ocsp/" + "A".repeat(5466)))).statusCode()).isEqualTo(414);
        HttpResponse<byte[]> limite = envoyer(HttpRequest.newBuilder(uri("/ocsp/" + "A".repeat(5465))));
        assertThat(limite.statusCode()).isEqualTo(200);
        HttpResponse<byte[]> horsBase64 = envoyer(HttpRequest.newBuilder(uri("/ocsp/pas*du*base64")));
        assertThat(horsBase64.statusCode()).isEqualTo(200);
        assertThat(horsBase64.headers().firstValue("Content-Type")).hasValue(OcspControleur.REPONSE);
        assertThat(new OCSPResp(horsBase64.body()).getStatus()).isEqualTo(OCSPRespBuilder.MALFORMED_REQUEST);
    }

    @Test
    void par_get_un_base64_contenant_des_barres_obliques_codees_recoit_la_reponse_du_protocole() throws Exception {
        // Le base64 d'une demande contient « / », parfois « // » : le chemin décodé n'est alors pas normalisé.
        for (String chemin : new String[] {"/ocsp/MA%2F%2FAA%3D%3D", "/ocsp/MA%2FAA%2F", "/ocsp/MA/AA=="}) {
            HttpResponse<byte[]> reponse = envoyer(HttpRequest.newBuilder(uri(chemin)));
            assertThat(reponse.statusCode()).as(chemin).isEqualTo(200);
            assertThat(new OCSPResp(reponse.body()).getStatus()).isEqualTo(OCSPRespBuilder.MALFORMED_REQUEST);
        }
    }
}
