package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.commun.domain.Condensats;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Quand;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * Rapport PDF de VinaSign Verify (ProduireRapportVerification, VS-191) : un tiers sans compte le demande pour le PDF du
 * scénario ; le texte qu'en extrait PDFBox dit le verdict, l'empreinte et les libellés des contrôles.
 */
public class EtapesRapportVerification {

    private static final String ROUTE = "/api/v1/verifications/rapport";

    @Autowired
    Api api;

    @Autowired
    tools.jackson.databind.ObjectMapper json;

    @Autowired
    EtapesSignature signature;

    private String langue;
    private String texte;

    @Quand("un tiers sans compte demande le rapport PDF de ce PDF en {string}")
    public void demander(String langueDemandee) throws Exception {
        langue = langueDemandee;
        MockHttpServletResponse r = api.executer(post(ROUTE).param("langue", langue).contentType(MediaType.APPLICATION_PDF).content(signature.pdf()));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        assertThat(r.getContentType()).isEqualTo(MediaType.APPLICATION_PDF_VALUE);
        try (PDDocument d = PDDocument.load(r.getContentAsByteArray())) {
            assertThat(d.getDocumentCatalog().getLanguage()).isEqualTo(langue);
            texte = new PDFTextStripper().getText(d).replaceAll("\\s+", " ");
        }
    }

    @Quand("un tiers sans compte demande le rapport PDF d'un fichier qui n'est pas un PDF")
    public void demanderNonPdf() throws Exception {
        api.executer(post(ROUTE).contentType(MediaType.APPLICATION_PDF).content(new byte[] {1, 2}));
    }

    @Alors("le rapport PDF dit {string}")
    public void dit(String attendu) {
        assertThat(texte).contains(attendu);
    }

    @Alors("le rapport PDF porte l'empreinte SHA-256 du PDF vérifié et la version de la liste de confiance")
    public void empreinteEtVersion() throws Exception {
        assertThat(texte.replace(" ", "")).contains(Condensats.sha256Hex(signature.pdf()));
        assertThat(texte).containsPattern(java.util.regex.Pattern.quote(libelle("texte-rapport-verification", "version-liste")) + " \\d+ ");
    }

    /** Même résultat que la vérification : le libellé de l'indication ETSI de chaque signature, au référentiel, figure au rapport. */
    @Alors("chaque contrôle du rapport PDF porte le libellé de son résultat de validation au référentiel")
    public void libellesDesControles() throws Exception {
        JsonNode verification = json.readTree(api.executer(post("/api/v1/verifications").contentType(MediaType.APPLICATION_PDF)
                .content(signature.pdf())).getContentAsString());
        assertThat(verification.get("signatures").isEmpty()).isFalse();
        for (JsonNode s : verification.get("signatures")) {
            assertThat(texte).contains(libelle("indication-validation", s.get("indication").asString()));
            if (!s.get("sousIndication").isNull()) {
                assertThat(texte).contains(libelle("sous-indication-validation", s.get("sousIndication").asString()));
            }
        }
    }

    private String libelle(String referentiel, String code) throws Exception {
        JsonNode ref = json.readTree(api.executer(get("/api/v1/referentiels/" + referentiel).param("langue", langue)).getContentAsString());
        for (JsonNode v : ref.get("valeurs")) {
            if (v.get("code").asString().equals(code)) {
                return v.get("libelle").asString();
            }
        }
        throw new AssertionError(code + " absent du référentiel " + referentiel);
    }
}
