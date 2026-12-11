package ca.vinaitsolution.vinasign.signature.infrastructure.rapport;

import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDMarkedContentReference;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureElement;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureNode;
import org.apache.pdfbox.pdmodel.documentinterchange.logicalstructure.PDStructureTreeRoot;
import org.apache.pdfbox.pdmodel.documentinterchange.markedcontent.PDPropertyList;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;

/**
 * Pages d'un PDF balisé (ISO 32000-1 § 14.7 et 14.8) : chaque ligne de texte est un contenu marqué, rattaché par son MCID
 * à son élément de structure, et l'arbre des parents permet de remonter du contenu à l'élément. Un élément qui déborde
 * continue sur la page suivante (référence de contenu marqué avec sa page). Ce qui n'est que décor est un artefact.
 */
final class PagesBalisees implements Closeable {

    static final PDRectangle FORMAT = PDRectangle.LETTER;
    static final float MARGE = 56f;
    static final float INTERLIGNE = 1.4f;

    private final PDDocument document;
    private final PDFont police;
    private final COSArray nums = new COSArray();
    private PDPage page;
    private PDPageContentStream flux;
    private COSArray parents;
    private float y;
    private int pages;

    PagesBalisees(PDDocument document, PDFont police) {
        this.document = document;
        this.police = police;
    }

    float largeurUtile() {
        return FORMAT.getWidth() - 2 * MARGE;
    }

    PDFont police() {
        return police;
    }

    /** Élément de structure ajouté à son parent, dans l'ordre de lecture. */
    static PDStructureElement element(String type, PDStructureNode parent) {
        PDStructureElement e = new PDStructureElement(type, parent);
        parent.appendKid(e);
        return e;
    }

    /** Réserve {@code hauteur} sur la page courante, ou commence une page si elle n'y tient plus. */
    void reserver(float hauteur) throws IOException {
        if (page == null || y - hauteur < MARGE) {
            nouvellePage();
        }
    }

    void descendre(float hauteur) {
        y -= hauteur;
    }

    float y() {
        return y;
    }

    /** Revient à une hauteur de la page courante (haut d'une rangée de tableau, pour sa seconde cellule). */
    void aller(float hauteur) {
        y = hauteur;
    }

    /** Une ligne de texte, contenu de l'élément {@code e}, à l'abscisse donnée et sur la ligne de base {@code base}. */
    void ligne(PDStructureElement e, String texte, float x, float base, Style style) throws IOException {
        int mcid = parents.size();
        COSDictionary proprietes = new COSDictionary();
        proprietes.setInt(COSName.MCID, mcid);
        flux.beginMarkedContent(COSName.getPDFName(e.getStructureType()), PDPropertyList.create(proprietes));
        flux.setLineWidth(style.taille() / 30f);
        flux.beginText();
        flux.setFont(police, style.taille());
        flux.setRenderingMode(style.accentue() ? RenderingMode.FILL_STROKE : RenderingMode.FILL);
        flux.newLineAtOffset(x, base);
        flux.showText(texte);
        flux.endText();
        flux.endMarkedContent();
        PDMarkedContentReference reference = new PDMarkedContentReference();
        reference.setMCID(mcid);
        reference.setPage(page);
        e.appendKid(reference);
        parents.add(e.getCOSObject());
    }

    /** Cadre décoratif (artefact) : il souligne le verdict, que le texte dit déjà. */
    void cadre(float x, float bas, float largeur, float hauteur) throws IOException {
        flux.beginMarkedContent(COSName.ARTIFACT);
        flux.setLineWidth(1.5f);
        flux.addRect(x, bas, largeur, hauteur);
        flux.stroke();
        flux.endMarkedContent();
    }

    /** Arbre des parents : pour chaque page, l'élément de structure de chacun de ses MCID. */
    void terminer(PDStructureTreeRoot racine) throws IOException {
        fermerFlux();
        COSDictionary arbre = new COSDictionary();
        arbre.setItem(COSName.NUMS, nums);
        racine.getCOSObject().setItem(COSName.PARENT_TREE, arbre);
        racine.setParentTreeNextKey(pages);
    }

    private void nouvellePage() throws IOException {
        fermerFlux();
        page = new PDPage(FORMAT);
        document.addPage(page);
        page.getCOSObject().setInt(COSName.STRUCT_PARENTS, pages);
        parents = new COSArray();
        nums.add(COSInteger.get(pages));
        nums.add(parents);
        pages++;
        flux = new PDPageContentStream(document, page);
        y = FORMAT.getHeight() - MARGE;
    }

    private void fermerFlux() throws IOException {
        if (flux != null) {
            flux.close();
            flux = null;
        }
    }

    @Override
    public void close() throws IOException {
        fermerFlux();
    }

    /** Corps du texte ; {@code accentue} épaissit le tracé, sans dépendre de la couleur (WCAG 1.4.1). */
    record Style(float taille, boolean accentue) {

        float hauteurLigne() {
            return taille * INTERLIGNE;
        }
    }

    /** Lignes que l'on peut écrire avec la police : texte remplacé, puis découpé à la largeur donnée. */
    static List<String> couper(String texte, PDFont police, float taille, float largeur) throws IOException {
        List<String> lignes = new ArrayList<>();
        for (String paragraphe : texte.split("\n", -1)) {
            couperParagraphe(paragraphe, police, taille, largeur, lignes);
        }
        return lignes;
    }

    private static void couperParagraphe(String paragraphe, PDFont police, float taille, float largeur, List<String> lignes) throws IOException {
        StringBuilder courante = new StringBuilder();
        for (String mot : paragraphe.strip().split(" +")) {
            String essai = courante.isEmpty() ? mot : courante + " " + mot;
            if (largeur(essai, police, taille) <= largeur) {
                courante.setLength(0);
                courante.append(essai);
                continue;
            }
            if (!courante.isEmpty()) {
                lignes.add(courante.toString());
            }
            courante.setLength(0);
            courante.append(couperMot(mot, police, taille, largeur, lignes));
        }
        lignes.add(courante.toString());
    }

    /** Un mot plus large que la colonne (une empreinte, un nom distinctif) est coupé là où il déborde. */
    private static String couperMot(String mot, PDFont police, float taille, float largeur, List<String> lignes) throws IOException {
        String reste = mot;
        while (largeur(reste, police, taille) > largeur) {
            int n = reste.length() - 1;
            while (n > 1 && largeur(reste.substring(0, n), police, taille) > largeur) {
                n--;
            }
            lignes.add(reste.substring(0, n));
            reste = reste.substring(n);
        }
        return reste;
    }

    static float largeur(String texte, PDFont police, float taille) throws IOException {
        return police.getStringWidth(texte) / 1000f * taille;
    }
}
