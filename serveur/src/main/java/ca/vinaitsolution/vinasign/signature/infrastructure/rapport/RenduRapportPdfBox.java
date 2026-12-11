package ca.vinaitsolution.vinasign.signature.infrastructure.rapport;

import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Bloc;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Intertitre;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Ligne;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Paragraphe;
import ca.vinaitsolution.vinasign.signature.application.dto.DocumentRapport.Tableau;
import ca.vinaitsolution.vinasign.signature.application.port.RenduRapportVerification;
import ca.vinaitsolution.vinasign.signature.infrastructure.rapport.PagesBalisees.Style;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentCatalog;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDMarkInfo;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureElement;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureTreeRoot;
import org.apache.pdfbox.pdmodel.documentinterchange.taggedpdf.PDTableAttributeObject;
import org.apache.pdfbox.pdmodel.documentinterchange.taggedpdf.StandardStructureTypes;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.interactive.viewerpreferences.PDViewerPreferences;
import org.springframework.stereotype.Component;

/**
 * Rapport de vérification en PDF (VS-191), avec PDFBox et en mémoire seulement. Accessible autant que PDFBox le permet
 * (PDF/UA-1 visé) : texte réel dans une police incorporée (Liberation Sans, livrée avec PDFBox) avec sa table Unicode,
 * langue et titre du document déclarés et affichés, structure balisée (titres hiérarchisés, paragraphes, tableaux à
 * en-têtes de ligne), décor en artefact. Un caractère que la police ne sait pas dessiner est remplacé par « ? ».
 */
@Component
class RenduRapportPdfBox implements RenduRapportVerification {

    static final String POLICE = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
    private static final Style TITRE = new Style(20f, true);
    private static final Style SECTION = new Style(14f, true);
    private static final Style SOUS_SECTION = new Style(12f, true);
    private static final Style VERDICT = new Style(13f, true);
    private static final Style CORPS = new Style(10.5f, false);
    private static final Style EN_TETE = new Style(10.5f, true);
    private static final float COLONNE = 180f;
    private static final float GOUTTIERE = 12f;
    private static final float RETRAIT = 10f;

    @Override
    public byte[] rendre(DocumentRapport rapport) {
        try (PDDocument document = new PDDocument(MemoryUsageSetting.setupMainMemoryOnly());
             ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            PDStructureTreeRoot racine = decrire(document, rapport);
            PDStructureElement corps = PagesBalisees.element(StandardStructureTypes.DOCUMENT, racine);
            try (PagesBalisees pages = new PagesBalisees(document, police(document))) {
                texte(pages, PagesBalisees.element(StandardStructureTypes.H1, corps), rapport.titre(), TITRE);
                for (Bloc bloc : rapport.blocs()) {
                    bloc(pages, corps, bloc);
                }
                pages.terminer(racine);
            }
            document.save(sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Mise en page du rapport de vérification impossible.", e);
        }
    }

    private static PDFont police(PDDocument document) throws IOException {
        try (InputStream ttf = PDDocument.class.getResourceAsStream(POLICE)) {
            return PDType0Font.load(document, ttf, true);
        }
    }

    private static void bloc(PagesBalisees pages, PDStructureElement corps, Bloc bloc) throws IOException {
        switch (bloc) {
            case Intertitre t -> texte(pages, PagesBalisees.element(t.niveau() == 2 ? StandardStructureTypes.H2 : StandardStructureTypes.H3, corps),
                    t.texte(), t.niveau() == 2 ? SECTION : SOUS_SECTION);
            case Paragraphe p when p.important() -> verdict(pages, PagesBalisees.element(StandardStructureTypes.P, corps), p.texte());
            case Paragraphe p -> texte(pages, PagesBalisees.element(StandardStructureTypes.P, corps), p.texte(), CORPS);
            case Tableau t -> tableau(pages, PagesBalisees.element(StandardStructureTypes.TABLE, corps), t);
        }
    }

    /** Titre ou paragraphe, ligne à ligne : il continue sur la page suivante s'il déborde. */
    private static void texte(PagesBalisees pages, PDStructureElement e, String texte, Style style) throws IOException {
        for (String ligne : lignes(pages, texte, style, pages.largeurUtile())) {
            pages.reserver(style.hauteurLigne());
            pages.descendre(style.hauteurLigne());
            ecrire(pages, e, ligne, PagesBalisees.MARGE, style);
        }
        pages.descendre(style.taille() * 0.6f);
    }

    /** Le verdict, encadré et en tracé épaissi : mis en évidence sans dépendre de la couleur. */
    private static void verdict(PagesBalisees pages, PDStructureElement e, String texte) throws IOException {
        List<String> lignes = lignes(pages, texte, VERDICT, pages.largeurUtile() - 2 * RETRAIT);
        float hauteur = lignes.size() * VERDICT.hauteurLigne() + 2 * RETRAIT;
        pages.reserver(hauteur);
        float haut = pages.y();
        pages.cadre(PagesBalisees.MARGE, haut - hauteur, pages.largeurUtile(), hauteur);
        pages.descendre(RETRAIT);
        for (String ligne : lignes) {
            pages.descendre(VERDICT.hauteurLigne());
            ecrire(pages, e, ligne, PagesBalisees.MARGE + RETRAIT, VERDICT);
        }
        pages.descendre(RETRAIT + CORPS.taille());
    }

    private static void tableau(PagesBalisees pages, PDStructureElement table, Tableau t) throws IOException {
        for (Ligne l : t.lignes()) {
            rangee(pages, PagesBalisees.element(StandardStructureTypes.TR, table), l);
        }
        pages.descendre(CORPS.taille());
    }

    /** Une rangée : l'en-tête de ligne (portée Row) à gauche, la valeur à droite ; la rangée ne se coupe pas entre deux pages. */
    private static void rangee(PagesBalisees pages, PDStructureElement tr, Ligne l) throws IOException {
        PDStructureElement th = PagesBalisees.element(StandardStructureTypes.TH, tr);
        PDTableAttributeObject portee = new PDTableAttributeObject();
        portee.setScope(PDTableAttributeObject.SCOPE_ROW);
        th.addAttribute(portee);
        PDStructureElement td = PagesBalisees.element(StandardStructureTypes.TD, tr);
        List<String> gauche = lignes(pages, l.libelle(), EN_TETE, COLONNE);
        List<String> droite = lignes(pages, l.valeur(), CORPS, pages.largeurUtile() - COLONNE - GOUTTIERE);
        float hauteur = Math.max(gauche.size(), droite.size()) * CORPS.hauteurLigne();
        pages.reserver(hauteur);
        float haut = pages.y();
        cellule(pages, th, gauche, PagesBalisees.MARGE, EN_TETE);
        pages.aller(haut);
        cellule(pages, td, droite, PagesBalisees.MARGE + COLONNE + GOUTTIERE, CORPS);
        pages.aller(haut - hauteur - CORPS.taille() * 0.4f);
    }

    private static void cellule(PagesBalisees pages, PDStructureElement e, List<String> lignes, float x, Style style) throws IOException {
        for (String ligne : lignes) {
            pages.descendre(style.hauteurLigne());
            ecrire(pages, e, ligne, x, style);
        }
    }

    /** Une ligne vide (paragraphe vide) ne produit aucun contenu marqué : elle ne fait que réserver sa place. */
    private static void ecrire(PagesBalisees pages, PDStructureElement e, String ligne, float x, Style style) throws IOException {
        if (!ligne.isEmpty()) {
            pages.ligne(e, ligne, x, pages.y() + style.taille() * 0.3f, style);
        }
    }

    private static List<String> lignes(PagesBalisees pages, String texte, Style style, float largeur) throws IOException {
        return PagesBalisees.couper(codable(texte, pages.police()), pages.police(), style.taille(), largeur);
    }

    /** Caractères dessinables : espaces et contrôles deviennent des espaces (sauts de ligne gardés), l'inconnu « ? ». */
    static String codable(String texte, PDFont police) {
        StringBuilder b = new StringBuilder();
        texte.codePoints().forEach(c -> b.append(glyphe(c, police)));
        return b.toString();
    }

    private static String glyphe(int c, PDFont police) {
        if (c == '\n') {
            return "\n";
        }
        if (Character.isISOControl(c) || Character.isSpaceChar(c)) {
            return " ";
        }
        String car = Character.toString(c);
        try {
            police.encode(car);
            return car;
        } catch (IOException | IllegalArgumentException introuvable) {
            return "?";
        }
    }

    /** Langue, titre affiché par le lecteur, marquage, métadonnées XMP et racine de la structure. */
    private static PDStructureTreeRoot decrire(PDDocument document, DocumentRapport rapport) throws IOException {
        PDDocumentCatalog catalogue = document.getDocumentCatalog();
        catalogue.setLanguage(rapport.langue());
        document.getDocumentInformation().setTitle(rapport.titre());
        PDViewerPreferences preferences = new PDViewerPreferences(new COSDictionary());
        preferences.setDisplayDocTitle(true);
        catalogue.setViewerPreferences(preferences);
        PDMarkInfo marquage = new PDMarkInfo();
        marquage.setMarked(true);
        catalogue.setMarkInfo(marquage);
        PDMetadata metadonnees = new PDMetadata(document);
        metadonnees.importXMPMetadata(xmp(rapport).getBytes(StandardCharsets.UTF_8));
        catalogue.setMetadata(metadonnees);
        PDStructureTreeRoot racine = new PDStructureTreeRoot();
        catalogue.setStructureTreeRoot(racine);
        return racine;
    }

    /** Titre et langue en Dublin Core, et l'identification PDF/UA-1 (ISO 14289-1 § 5). */
    static String xmp(DocumentRapport rapport) {
        return "<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>"
                + "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">"
                + "<rdf:Description rdf:about=\"\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:pdfuaid=\"http://www.aiim.org/pdfua/ns/id/\">"
                + "<dc:title><rdf:Alt><rdf:li xml:lang=\"x-default\">" + echapper(rapport.titre()) + "</rdf:li></rdf:Alt></dc:title>"
                + "<dc:language><rdf:Bag><rdf:li>" + echapper(rapport.langue()) + "</rdf:li></rdf:Bag></dc:language>"
                + "<pdfuaid:part>1</pdfuaid:part>"
                + "</rdf:Description></rdf:RDF></x:xmpmeta><?xpacket end=\"w\"?>";
    }

    static String echapper(String texte) {
        return texte.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
