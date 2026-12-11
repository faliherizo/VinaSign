package ca.vinaitsolution.vinasign.signature;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.commun.domain.Condensats;
import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import ca.vinaitsolution.vinasign.signature.infrastructure.cle.ClePkcs12;
import ca.vinaitsolution.vinasign.signature.infrastructure.pades.CachetPades;
import ca.vinaitsolution.vinasign.signature.infrastructure.verification.VerificateurPadesTest;
import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import ca.vinaitsolution.vinasign.support.StockageDeTest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * VS-191 — rapport PDF de VinaSign Verify : publique, sans compte, la même vérification que {@code POST /api/v1/verifications},
 * rédigée avec les libellés des référentiels dans la langue demandée ; le document soumis n'est ni écrit sur disque ni journalisé.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDeTest.class)
@ExtendWith(OutputCaptureExtension.class)
class RapportVerificationApiTest {

    private static final String ROUTE = "/api/v1/verifications/rapport";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private static byte[] pdfScelle() throws Exception {
        return new CachetPades(new ClePkcs12(Certificats.magasin(Files.createTempDirectory("r"), "RSA", "s".toCharArray()), "s".toCharArray()),
                null, Clock.systemUTC()).scellerPdf(VerificateurPadesTest.pdf(), "x");
    }

    private MockHttpServletResponse rapport(MockHttpServletRequestBuilder requete) throws Exception {
        return mvc.perform(requete).andReturn().getResponse();
    }

    private static MockHttpServletRequestBuilder demande(byte[] pdf) {
        return MockMvcRequestBuilders.post(ROUTE).contentType(MediaType.APPLICATION_PDF).content(pdf);
    }

    /** Texte extrait par PDFBox, blancs normalisés : une phrase coupée en fin de ligne se relit d'un seul tenant. */
    private static String texte(byte[] pdf) throws IOException {
        try (PDDocument d = PDDocument.load(pdf)) {
            return new PDFTextStripper().getText(d).replaceAll("\\s+", " ");
        }
    }

    @Test
    void un_tiers_telecharge_sans_compte_le_rapport_du_meme_resultat_que_la_verification() throws Exception {
        byte[] pdf = pdfScelle();
        JsonNode verification = json.readTree(mvc.perform(MockMvcRequestBuilders.post("/api/v1/verifications").contentType("application/pdf")
                .content(pdf)).andReturn().getResponse().getContentAsString());
        MockHttpServletResponse r = rapport(demande(pdf).header("Accept-Language", "fr-CA,fr;q=0.9,en;q=0.8"));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        assertThat(r.getContentType()).isEqualTo(MediaType.APPLICATION_PDF_VALUE);
        assertThat(r.getHeader("Content-Disposition")).isEqualTo("attachment; filename=\"rapport-verification.pdf\"");
        assertThat(r.getHeader("Cache-Control")).contains("no-store");
        String texte = texte(r.getContentAsByteArray());
        assertThat(verification.get("signatures").get(0).get("sousIndication").asString()).isEqualTo("no-certificate-chain-found");
        assertThat(texte).containsSubsequence("Rapport de vérification VinaSign Verify", "Résultat",
                "Le document est intact, mais une signature ne remonte pas à une ancre de confiance VinaSign.",
                "Vérifiez auprès de l'expéditeur", "Document vérifié", "Empreinte SHA-256", "Version de la liste de confiance VinaSign",
                verification.get("niveau").asString(), "Détail des contrôles", "Signature 1", "Validation ETSI EN 319 102-1", "Indéterminé",
                "Hors de la liste de confiance VinaSign", "Ce que ce rapport n'atteste pas");
        assertThat(texte.replaceAll("\\s", "")).contains(Condensats.sha256Hex(pdf));
        try (PDDocument d = PDDocument.load(r.getContentAsByteArray())) {
            assertThat(d.getDocumentCatalog().getLanguage()).isEqualTo("fr");
            assertThat(d.getDocumentInformation().getTitle()).isEqualTo("Rapport de vérification VinaSign Verify");
        }
    }

    @Test
    void le_rapport_est_dans_la_langue_demandee_par_parametre_ou_par_le_navigateur() throws Exception {
        byte[] pdf = VerificateurPadesTest.pdf();
        assertThat(texte(rapport(demande(pdf).param("langue", "en")).getContentAsByteArray()))
                .contains("VinaSign Verify verification report", "This document contains no electronic signature.", "No signature to check.");
        assertThat(texte(rapport(demande(pdf).header("Accept-Language", "en-US,en;q=0.9")).getContentAsByteArray()))
                .contains("What this report does not attest");
        assertThat(texte(rapport(demande(pdf).header("Accept-Language", "de-DE")).getContentAsByteArray()))
                .as("langue non offerte : langue principale").contains("Ce document ne contient aucune signature électronique.");
        assertThat(texte(rapport(demande(pdf)).getContentAsByteArray())).contains("Rapport de vérification VinaSign Verify");
        assertThat(rapport(demande(pdf).param("langue", "français")).getStatus()).isEqualTo(400);
    }

    @Test
    void les_refus_sont_ceux_de_la_verification() throws Exception {
        assertThat(rapport(demande(new byte[] {1, 2})).getStatus()).isEqualTo(400);
        assertThat(rapport(MockMvcRequestBuilders.post(ROUTE).contentType(MediaType.APPLICATION_JSON).content("{}")).getStatus()).isEqualTo(415);
        assertThat(rapport(MockMvcRequestBuilders.post(ROUTE).contentType(MediaType.APPLICATION_PDF).content(new byte[0])).getStatus()).isEqualTo(400);
    }

    /** PDF/UA-1 jugé par veraPDF (règles vérifiables par machine ; le reste relève d'une revue humaine, ISO 14289-1). */
    @Test
    void le_rapport_est_conforme_pdf_ua_1_selon_verapdf() throws Exception {
        byte[] rapport = rapport(demande(pdfScelle())).getContentAsByteArray();
        String verdict = StockageDeTest.rapportVeraPdf(rapport, "ua1");
        assertThat(StockageDeTest.conforme(verdict)).as(verdict.substring(0, Math.min(1500, verdict.length()))).isTrue();
    }

    /**
     * Le document vérifié est traité en mémoire puis oublié : ni la vérification ni le rapport ne l'écrivent dans le dossier
     * temporaire, et ni son contenu ni son empreinte n'apparaissent au journal.
     */
    @Test
    void le_document_verifie_n_est_ni_ecrit_sur_disque_ni_journalise(CapturedOutput sortie) throws Exception {
        String marqueur = "VS191-" + UUID.randomUUID();
        byte[] pdf = (new String(VerificateurPadesTest.pdf(), StandardCharsets.ISO_8859_1) + "\n%" + marqueur + "\n").getBytes(StandardCharsets.ISO_8859_1);
        Instant debut = Instant.now().minusSeconds(1);
        assertThat(mvc.perform(MockMvcRequestBuilders.post("/api/v1/verifications").contentType("application/pdf").content(pdf))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(rapport(demande(pdf)).getStatus()).isEqualTo(200);
        assertThat(sortie.getAll()).doesNotContain(marqueur).doesNotContain(Condensats.sha256Hex(pdf));
        assertThat(ecritsDepuis(Path.of(System.getProperty("java.io.tmpdir")), debut, marqueur.getBytes(StandardCharsets.ISO_8859_1))).isEmpty();
    }

    /** Fichiers du dossier (sur quatre niveaux) écrits depuis l'instant donné et qui contiennent le marqueur ; un sous-dossier interdit est sauté. */
    private static java.util.List<Path> ecritsDepuis(Path dossier, Instant depuis, byte[] marqueur) throws IOException {
        java.util.List<Path> trouves = new java.util.ArrayList<>();
        Files.walkFileTree(dossier, java.util.Set.of(), 4, new java.nio.file.SimpleFileVisitor<>() {
            @Override
            public java.nio.file.FileVisitResult visitFile(Path f, java.nio.file.attribute.BasicFileAttributes a) {
                if (a.isRegularFile() && a.lastModifiedTime().toInstant().isAfter(depuis) && a.size() < 50_000_000 && contient(f, marqueur)) {
                    trouves.add(f);
                }
                return java.nio.file.FileVisitResult.CONTINUE;
            }

            @Override
            public java.nio.file.FileVisitResult visitFileFailed(Path f, IOException interdit) {
                return java.nio.file.FileVisitResult.CONTINUE;
            }
        });
        return trouves;
    }

    private static boolean contient(Path f, byte[] marqueur) {
        try {
            return new String(Files.readAllBytes(f), StandardCharsets.ISO_8859_1).contains(new String(marqueur, StandardCharsets.ISO_8859_1));
        } catch (IOException illisible) {
            return false;
        }
    }
}
