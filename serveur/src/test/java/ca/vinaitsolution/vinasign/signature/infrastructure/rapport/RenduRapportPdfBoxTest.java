package ca.vinaitsolution.vinasign.signature.infrastructure.rapport;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Intertitre;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Ligne;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Paragraphe;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Tableau;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureElement;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureNode;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

/** VS-191 — mise en page du rapport : texte réel, langue, titre, structure balisée, pagination. */
class RenduRapportPdfBoxTest {

    private final RenduRapportPdfBox rendu = new RenduRapportPdfBox();

    private static DocumentRapport rapport(String limites) {
        return new DocumentRapport("fr", "Rapport de vérification & <essai>", List.of(
                new Intertitre(2, "Résultat"),
                new Paragraphe("Les signatures sont valides et le document n'a pas été modifié depuis.", true),
                new Paragraphe("Paragraphe\n\nsur deux alinéas", false),
                new Intertitre(2, "Document vérifié"),
                new Tableau(List.of(new Ligne("Empreinte SHA-256", "ab".repeat(32)), new Ligne("Signée par", "CN=Émilie Tremblay,O=VinaSign"))),
                new Intertitre(3, "Signature 1"),
                new Paragraphe(limites, false)));
    }

    @Test
    void le_texte_est_reel_et_se_lit_dans_l_ordre() throws IOException {
        try (PDDocument pdf = PDDocument.load(rendu.rendre(rapport("Ce que ce rapport n'atteste pas.")))) {
            String texte = new PDFTextStripper().getText(pdf);
            assertThat(texte).containsSubsequence("Rapport de vérification & <essai>", "Résultat", "Les signatures sont valides",
                    "Document vérifié", "Empreinte SHA-256", "Signée par", "CN=Émilie Tremblay", "Signature 1", "Ce que ce rapport n'atteste pas.");
            assertThat(texte.replaceAll("\\s", "")).contains("ab".repeat(32));
        }
    }

    @Test
    void langue_titre_affiche_marquage_police_incorporee_et_identification_pdf_ua() throws IOException {
        try (PDDocument pdf = PDDocument.load(rendu.rendre(rapport("x")))) {
            var catalogue = pdf.getDocumentCatalog();
            assertThat(catalogue.getLanguage()).isEqualTo("fr");
            assertThat(pdf.getDocumentInformation().getTitle()).isEqualTo("Rapport de vérification & <essai>");
            assertThat(catalogue.getViewerPreferences().displayDocTitle()).isTrue();
            assertThat(catalogue.getMarkInfo().isMarked()).isTrue();
            String xmp = new String(catalogue.getMetadata().toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
            assertThat(xmp).contains("<pdfuaid:part>1</pdfuaid:part>", "Rapport de vérification &amp; &lt;essai&gt;", "<rdf:li>fr</rdf:li>");
            PDFont police = pdf.getPage(0).getResources().getFont(pdf.getPage(0).getResources().getFontNames().iterator().next());
            assertThat(police.isEmbedded()).isTrue();
            assertThat(police.getName()).contains("LiberationSans");
        }
    }

    @Test
    void la_structure_suit_l_ordre_de_lecture_avec_titres_tableaux_et_en_tetes_de_ligne() throws IOException {
        try (PDDocument pdf = PDDocument.load(rendu.rendre(rapport("x")))) {
            PDStructureElement document = (PDStructureElement) pdf.getDocumentCatalog().getStructureTreeRoot().getKids().get(0);
            assertThat(document.getStructureType()).isEqualTo("Document");
            assertThat(types(document)).containsExactly("H1", "H2", "P", "P", "H2", "Table", "H3", "P");
            PDStructureElement table = (PDStructureElement) document.getKids().get(5);
            PDStructureElement rangee = (PDStructureElement) table.getKids().get(0);
            assertThat(types(rangee)).containsExactly("TH", "TD");
            PDStructureElement th = (PDStructureElement) rangee.getKids().get(0);
            assertThat(th.getAttributes().getObject(0).getCOSObject().getNameAsString(COSName.getPDFName("Scope"))).isEqualTo("Row");
        }
    }

    @Test
    void un_long_texte_continue_sur_d_autres_pages_et_chaque_contenu_marque_retrouve_son_element() throws IOException {
        String long_ = String.join(" ", java.util.Collections.nCopies(1500, "vérification"));
        try (PDDocument pdf = PDDocument.load(rendu.rendre(rapport(long_)))) {
            assertThat(pdf.getNumberOfPages()).isGreaterThan(1);
            COSArray nums = (COSArray) ((COSDictionary) pdf.getDocumentCatalog().getStructureTreeRoot().getCOSObject()
                    .getDictionaryObject(COSName.PARENT_TREE)).getDictionaryObject(COSName.NUMS);
            assertThat(nums.size()).isEqualTo(2 * pdf.getNumberOfPages());
            assertThat(pdf.getDocumentCatalog().getStructureTreeRoot().getParentTreeNextKey()).isEqualTo(pdf.getNumberOfPages());
            for (int i = 0; i < pdf.getNumberOfPages(); i++) {
                assertThat(pdf.getPage(i).getStructParents()).isEqualTo(i);
                assertThat(((COSArray) nums.getObject(2 * i + 1)).size()).isPositive();
            }
            assertThat(new PDFTextStripper().getText(pdf)).contains("vérification vérification");
        }
    }

    @Test
    void un_caractere_hors_de_la_police_devient_un_point_d_interrogation_et_les_espaces_speciaux_des_espaces() throws IOException {
        try (PDDocument doc = new PDDocument(); InputStream ttf = PDDocument.class.getResourceAsStream(RenduRapportPdfBox.POLICE)) {
            PDFont police = PDType0Font.load(doc, ttf, true);
            assertThat(RenduRapportPdfBox.codable("a b\tc\nd漢", police)).isEqualTo("a b c\nd?");
        }
    }

    @Test
    void un_mot_plus_large_que_la_colonne_est_coupe() throws IOException {
        try (PDDocument doc = new PDDocument(); InputStream ttf = PDDocument.class.getResourceAsStream(RenduRapportPdfBox.POLICE)) {
            PDFont police = PDType0Font.load(doc, ttf, true);
            List<String> lignes = PagesBalisees.couper("début " + "f".repeat(200) + " fin", police, 10f, 100f);
            assertThat(lignes.size()).isGreaterThan(3);
            assertThat(lignes.get(0)).isEqualTo("début");
            assertThat(String.join("", lignes.subList(1, lignes.size()))).startsWith("f".repeat(200));
            assertThat(lignes).allMatch(l -> largeur(l, police) <= 100f);
        }
    }

    private static float largeur(String l, PDFont police) {
        try {
            return PagesBalisees.largeur(l, police, 10f);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> types(PDStructureNode n) {
        List<String> t = new ArrayList<>();
        n.getKids().forEach(k -> t.add(((PDStructureElement) k).getStructureType()));
        return t;
    }
}
