package ca.vinaitsolution.vinasign.confiance;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import ca.vinaitsolution.vinasign.support.ServiceConfianceDEssai;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * VS-175 — page publique des ancres de confiance : sans authentification, la plateforme relaie ce que le connecteur
 * public des services de confiance publie, avec des liens vers l'adresse publique configurée, jamais vers son adresse
 * de lecture.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDeTest.class)
class AncresDeConfianceApiTest {

    private static final ServiceConfianceDEssai SERVICE;

    static {
        try {
            SERVICE = new ServiceConfianceDEssai();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void configuration(DynamicPropertyRegistry r) {
        r.add("vinasign.confiance.publication.url", () -> SERVICE.adresse().toString());
        r.add("vinasign.confiance.publication.adresse-publique", () -> "https://pki.exemple.ca");
    }

    @AfterAll
    static void arreter() {
        SERVICE.close();
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test
    void les_ancres_publiees_sont_servies_sans_compte_avec_des_liens_vers_l_adresse_publique() throws Exception {
        MockHttpServletResponse r = mvc.perform(MockMvcRequestBuilders.get("/api/v1/trust-anchors")).andReturn().getResponse();
        assertEquals(200, r.getStatus(), r.getContentAsString());
        assertEquals("max-age=300, public", r.getHeader("Cache-Control"));
        JsonNode a = json.readTree(r.getContentAsString(StandardCharsets.UTF_8));
        assertTrue(a.get("publiees").asBoolean());

        JsonNode racine = a.get("certificats").get(0);
        assertEquals("racine", racine.get("code").asString());
        assertEquals("Racine VinaSign ESSAI", racine.get("nom").asString());
        assertEquals(ServiceConfianceDEssai.EMPREINTE_RACINE, racine.get("empreinteSha256").asString());
        assertEquals("2046-12-18T00:00:00Z", racine.get("fin").asString());
        assertEquals("https://pki.exemple.ca/ac/racine.cer", racine.get("fichier").get("adresse").asString());
        assertEquals(512, racine.get("fichier").get("taille").asLong());

        JsonNode crl = a.get("revocations").get(0);
        assertEquals(1, a.get("revocations").size());
        assertEquals("signatures", crl.get("autorite").asString());
        assertEquals(SERVICE.prochaineMiseAJour().toString(), java.time.Instant.parse(crl.get("prochaineMiseAJour").asString()).toString());
        assertEquals("https://pki.exemple.ca/crl/signatures.crl", crl.get("fichier").get("adresse").asString());

        JsonNode pc = a.get("politiques").get(0);
        assertEquals("pc-icp-vina", pc.get("code").asString());
        assertEquals("1.0", pc.get("version").asString());
        assertEquals("2027-05-28", pc.get("date").asString());
        assertEquals("https://pki.exemple.ca/politiques/pc-icp-vina.pdf", pc.get("fichier").get("adresse").asString());
        JsonNode sansVersion = a.get("politiques").get(1).path("version");
        assertTrue(sansVersion.isMissingNode() || sansVersion.isNull());

        assertFalse(r.getContentAsString().contains("127.0.0.1"), "l'adresse de lecture n'est jamais offerte aux navigateurs");
    }
}
