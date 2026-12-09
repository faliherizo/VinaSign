package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ca.vinaitsolution.vinasign.confiance.domain.AttestationIdentite;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** VS-173 — une réponse d'émission individuelle sans certificat est refusée. */
class EmissionIndividuelleHttpTest {

    private static final AttestationIdentite A = new AttestationIdentite("f", "m", "a", "r", Instant.EPOCH);

    private static String repondre(String corps) {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://confiance");
        MockRestServiceServer serveur = MockRestServiceServer.bindTo(builder).build();
        serveur.expect(requestTo("https://confiance/interne/v1/enregistrement/certificats-individuels")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(corps, MediaType.APPLICATION_JSON));
        EmissionIndividuelleHttp http = new EmissionIndividuelleHttp(builder.build(), new EmissionIndividuelleHttp.Profil("s", "p", "plateforme"));
        try {
            return new String(http.emettre("CN=X", new byte[] {1}, A));
        } finally {
            serveur.verify();
        }
    }

    @Test
    void le_certificat_delivre_est_decode_et_une_reponse_sans_certificat_est_refusee() {
        assertEquals("ok", repondre("{\"numero\":\"1\",\"certificat\":\"b2s=\"}"));
        assertThrows(IllegalStateException.class, () -> repondre("{\"numero\":\"1\"}"));
        assertThrows(IllegalStateException.class, () -> repondre(""));
    }
}
