package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ca.vinaitsolution.vinasign.commun.domain.Condensats;
import ca.vinaitsolution.vinasign.enveloppe.application.ExpirerEnveloppes;
import ca.vinaitsolution.vinasign.enveloppe.infrastructure.Bureautique;
import ca.vinaitsolution.vinasign.enveloppe.infrastructure.Pdfs;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Documents d'une enveloppe : dépôt par URL présignée et contrôle (DeposerDocument), champs placés (DefinirChamps) ou par
 * ancres (PlacerParAncres), téléchargement d'une version (TelechargerDocument) et expiration (ExpirerEnveloppes). Stockage,
 * antivirus et conversion sont réels (StockageDeTest).
 */
public class EtapesEnveloppeDocument {

    @Autowired
    EtapesEnveloppe enveloppes;

    @Autowired
    Api api;

    /** Accès direct : Api est un mandataire de portée scénario, ses champs ne se lisent pas à travers lui. */
    @Autowired
    com.fasterxml.jackson.databind.ObjectMapper json;

    @Autowired
    ExpirerEnveloppes expiration;

    /** Accès brut au conteneur : le port de stockage refuse toute réécriture, l'altération simule un accès hors de VinaSign. */
    @Autowired
    com.azure.storage.blob.BlobContainerClient conteneur;

    private byte[] fichier;
    private String depot;
    private String urlDepot;
    private Instant expirationDepot;
    private byte[] telecharge;

    byte[] fichierDepose() {
        return fichier;
    }

    // ---------------------------------------------------------------- dépôt (DeposerDocument)

    @Quand("{string} demande une URL de dépôt de document pour l'enveloppe")
    public void demanderDepot(String acteur) throws Exception {
        MockHttpServletResponse r = enveloppes.appel(acteur, post("/api/v1/envelopes/" + enveloppes.enveloppe() + "/documents"), null);
        if (r.getStatus() == 201) {
            JsonNode d = enveloppes.corps(r);
            depot = d.get("id").asText();
            urlDepot = URI.create(d.get("url").asText()).getPath();
            expirationDepot = Instant.parse(d.get("expireLe").asText());
        }
    }

    private MockHttpServletResponse televerser(byte[] contenu) throws Exception {
        return api.executer(put(urlDepot).contentType("application/octet-stream").content(contenu));
    }

    private void deposer(String acteur, byte[] contenu) throws Exception {
        demanderDepot(acteur);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(201);
        fichier = contenu;
        MockHttpServletResponse r = televerser(contenu);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(204);
    }

    @Quand("{string} dépose un PDF de {int} pages dans l'enveloppe")
    public void deposerPdf(String acteur, int pages) throws Exception {
        deposer(acteur, Pdfs.pages(pages));
    }

    @Quand("{string} dépose un document Word dans l'enveloppe")
    public void deposerWord(String acteur) throws Exception {
        deposer(acteur, Bureautique.docx("Contrat de service"));
    }

    @Quand("{string} dépose un document {string} dans l'enveloppe")
    public void deposerNonConforme(String acteur, String nature) throws Exception {
        deposer(acteur, switch (nature) {
            case "texte" -> "Ceci n'est pas un PDF".getBytes(StandardCharsets.UTF_8);
            case "chiffré" -> Pdfs.chiffre();
            case "tronqué" -> "%PDF-1.7 tronqué".getBytes(StandardCharsets.UTF_8);
            // Fichier d'essai antivirus normalisé (EICAR), assemblé à l'exécution pour que ce source ne soit pas lui-même signalé.
            case "infecté" -> ("X5O!P%@AP[4\\PZX54(P^)7CC)7}$" + "EICAR-STANDARD-ANTIVIRUS-" + "TEST-FILE!$H+H*").getBytes(StandardCharsets.US_ASCII);
            default -> throw new IllegalArgumentException("Nature de document inconnue du scénario : " + nature);
        });
    }

    @Quand("{string} confirme le dépôt du document")
    public void confirmer(String acteur) throws Exception {
        enveloppes.appel(acteur, post("/api/v1/envelopes/" + enveloppes.enveloppe() + "/documents/" + depot + "/confirmation"), null);
    }

    @Quand("{string} confirme un dépôt de document jamais demandé")
    public void confirmerInconnu(String acteur) throws Exception {
        enveloppes.appel(acteur, post("/api/v1/envelopes/" + enveloppes.enveloppe() + "/documents/" + UUID.randomUUID() + "/confirmation"), null);
    }

    @Quand("un fichier vide est téléversé à l'URL de dépôt du document")
    public void televerserVide() throws Exception {
        televerser(new byte[0]);
    }

    @Quand("un PDF est téléversé à l'URL de dépôt du document")
    public void televerserPdf() throws Exception {
        televerser(Pdfs.pages(1));
    }

    @Quand("un PDF est téléversé à une URL de dépôt de document inventée")
    public void televerserInconnu() throws Exception {
        api.executer(put("/api/v1/depots/" + UUID.randomUUID()).contentType("application/pdf").content(Pdfs.pages(1)));
    }

    @Etantdonné("{string} a déposé et confirmé un PDF de {int} pages dans l'enveloppe")
    public void depotConfirme(String acteur, int pages) throws Exception {
        deposerPdf(acteur, pages);
        confirmer(acteur);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
    }

    @Etantdonné("{string} a déposé et confirmé un document dont les pages portent les textes :")
    public void depotAvecTextes(String acteur, DataTable pages) throws Exception {
        List<Object[]> contenu = new ArrayList<>();
        pages.asList().forEach(texte -> contenu.add(new Object[] {texte, 72, 150}));
        deposer(acteur, Pdfs.avecTextes(contenu.toArray(Object[][]::new)));
        confirmer(acteur);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
    }

    @Alors("la version originale du document porte l'empreinte SHA-256 du fichier déposé et {int} pages")
    public void versionOriginale(int pages) throws Exception {
        JsonNode version = enveloppes.corps(api.reponse()).get("documents").get(0);
        assertThat(version.get("nature").asText()).isEqualTo("original");
        assertThat(version.get("sha256").asText()).isEqualTo(Condensats.sha256Hex(fichier));
        assertThat(version.get("pages").asInt()).isEqualTo(pages);
    }

    @Alors("la version originale du document compte {int} page(s)")
    public void pagesConverties(int pages) throws Exception {
        JsonNode version = enveloppes.corps(api.reponse()).get("documents").get(0);
        assertThat(version.get("nature").asText()).isEqualTo("original");
        assertThat(version.get("pages").asInt()).isEqualTo(pages);
    }

    @Alors("l'URL de dépôt du document expirait dans {int} minutes au plus")
    public void urlEphemere(int minutes) {
        assertThat(expirationDepot).isBefore(Instant.now().plusSeconds(60L * minutes + 1));
    }

    // ---------------------------------------------------------------- champs (DefinirChamps)

    private ObjectNode champ(String signataire, String type, String libelle, int page) throws Exception {
        return json.createObjectNode().put("signataire", enveloppes.signataires.getOrDefault(signataire, signataire))
                .put("type", enveloppes.codeExistant("type-champ", type)).put("libelle", libelle).put("page", page)
                .put("x", 0.1).put("y", page == 1 ? 0.1 : 0.8).put("largeur", 0.3).put("hauteur", 0.06).put("obligatoire", true);
    }

    @Quand("{string} place les champs de l'enveloppe :")
    public void placer(String acteur, DataTable table) throws Exception {
        placer(acteur, table.asMaps());
    }

    void placer(String acteur, List<Map<String, String>> lignes) throws Exception {
        ArrayNode liste = json.createArrayNode();
        int rang = 0;
        for (Map<String, String> l : lignes) {
            ObjectNode c = champ(l.get("signataire"), l.get("type"), l.get("libelle"), Integer.parseInt(l.get("page")));
            c.put("x", 0.1 + 0.3 * (rang++ % 2));
            liste.add(c);
        }
        enveloppes.appel(acteur, put("/api/v1/envelopes/" + enveloppes.enveloppe() + "/fields"), liste);
    }

    @Etantdonné("{string} a placé les champs de l'enveloppe :")
    public void places(String acteur, DataTable table) throws Exception {
        places(acteur, table.asMaps());
    }

    void places(String acteur, List<Map<String, String>> lignes) throws Exception {
        placer(acteur, lignes);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
    }

    @Quand("{string} place un champ d'enveloppe mal formé : {string}")
    public void champMalForme(String acteur, String defaut) throws Exception {
        String premier = enveloppes.signataires.keySet().iterator().next();
        ObjectNode c = champ(premier, "texte", "Nom", 1);
        switch (defaut) {
            case "page inexistante" -> c.put("page", 99);
            case "signataire inconnu" -> c.put("signataire", UUID.randomUUID().toString());
            case "type absent du référentiel" -> c.put("type", ca.vinaitsolution.vinasign.support.Fabrique.codeUnique("inconnu"));
            case "hors de la page" -> c.put("x", 0.95);
            default -> throw new IllegalArgumentException("Défaut inconnu du scénario : " + defaut);
        }
        enveloppes.appel(acteur, put("/api/v1/envelopes/" + enveloppes.enveloppe() + "/fields"), json.createArrayNode().add(c));
    }

    @Quand("{string} retire tous les champs de l'enveloppe")
    public void retirerChamps(String acteur) throws Exception {
        enveloppes.appel(acteur, put("/api/v1/envelopes/" + enveloppes.enveloppe() + "/fields"), json.createArrayNode());
    }

    @Quand("{string} lit les champs de l'enveloppe")
    public void lireChamps(String acteur) throws Exception {
        enveloppes.appel(acteur, get("/api/v1/envelopes/" + enveloppes.enveloppe() + "/fields"), null);
    }

    @Quand("{string} lit les champs d'une enveloppe qui n'existe pas")
    public void lireChampsInconnue(String acteur) throws Exception {
        enveloppes.appel(acteur, get("/api/v1/envelopes/" + UUID.randomUUID() + "/fields"), null);
    }

    @Alors("les champs lus de l'enveloppe sont {int}, dont {int} pour {string}")
    public void champsLus(int total, int pour, String signataire) throws Exception {
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
        JsonNode champs = enveloppes.corps(api.reponse());
        assertThat(champs.size()).isEqualTo(total);
        assertThat(champs.findValuesAsText("signataire").stream().filter(enveloppes.signataires.get(signataire)::equals).count()).isEqualTo(pour);
    }

    @Alors("chaque signataire de l'enveloppe a exactement une zone de signature")
    public void uneZoneParSignataire() throws Exception {
        JsonNode champs = enveloppes.corps(enveloppes.appel(enveloppes.createur(), get("/api/v1/envelopes/" + enveloppes.enveloppe() + "/fields"), null));
        String signature = enveloppes.codeExistant("type-champ", "signature");
        for (String id : enveloppes.signataires.values()) {
            long zones = 0;
            for (JsonNode c : champs) {
                if (c.get("signataire").asText().equals(id) && c.get("type").asText().equals(signature)) {
                    zones++;
                }
            }
            assertThat(zones).as("zones de signature de " + id).isEqualTo(1);
        }
    }

    // ---------------------------------------------------------------- ancres (PlacerParAncres)

    @Quand("{string} place par l'ancre {string} un champ {string} pour le signataire d'ordre {int}")
    public void ancrer(String acteur, String ancre, String type, int ordre) throws Exception {
        ObjectNode a = json.createObjectNode().put("ancre", ancre).put("ordre", ordre).put("type", enveloppes.codeExistant("type-champ", type))
                .put("libelle", "Champ ancré").put("largeur", 0.3).put("hauteur", 0.06).put("obligatoire", true);
        enveloppes.appel(acteur, put("/api/v1/envelopes/" + enveloppes.enveloppe() + "/fields/anchors"), json.createArrayNode().add(a));
    }

    @Alors("un champ est placé à chaque page qui porte l'ancre, pour {string}")
    public void champsAncres(String signataire) throws Exception {
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
        JsonNode champs = enveloppes.corps(api.reponse());
        List<Integer> pages = new ArrayList<>();
        champs.forEach(c -> {
            pages.add(c.get("page").asInt());
            assertThat(c.get("signataire").asText()).isEqualTo(enveloppes.signataires.get(signataire));
        });
        assertThat(pages).containsExactly(1, 2);
    }

    @Alors("le refus de l'API des enveloppes nomme {string}")
    public void messageNomme(String attendu) throws Exception {
        assertThat(enveloppes.corps(api.reponse()).get("detail").asText()).contains(attendu);
    }

    // ---------------------------------------------------------------- téléchargement (TelechargerDocument)

    @Quand("{string} télécharge la version {string} du document")
    public void telecharger(String acteur, String nature) throws Exception {
        MockHttpServletResponse r = enveloppes.appel(acteur, get("/api/v1/envelopes/" + enveloppes.enveloppe() + "/documents/"
                + enveloppes.codeExistant("nature-document", nature)), null);
        telecharge = r.getContentAsByteArray();
    }

    byte[] telecharge() {
        return telecharge;
    }

    @Alors("le document téléchargé est, à l'octet près, le fichier déposé")
    public void memeOctets() {
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(telecharge).isEqualTo(fichier);
    }

    @Etantdonné("le document original de l'enveloppe est altéré dans le stockage")
    public void alterer() {
        String cle = enveloppes.base().queryForObject("SELECT cle_objet FROM version_document WHERE enveloppe_id = ?::uuid AND nature = 'original'",
                String.class, enveloppes.enveloppe());
        conteneur.getBlobClient(cle).upload(com.azure.core.util.BinaryData.fromBytes(Pdfs.pages(1)), true);
    }

    @Quand("{string} tente de télécharger la version {string} du document")
    public void tenterTelecharger(String acteur, String nature) {
        try {
            telecharger(acteur, nature);
        } catch (Exception e) {
            telecharge = null;
        }
    }

    @Alors("aucun document n'est rendu")
    public void aucunDocument() {
        assertThat(telecharge == null || api.reponse().getStatus() >= 400).isTrue();
        assertThat(telecharge).isNotEqualTo(Pdfs.pages(1));
    }

    // ---------------------------------------------------------------- expiration (ExpirerEnveloppes)

    @Quand("l'échéance de l'enveloppe passe et la plateforme expire les enveloppes échues deux fois")
    public void expirer() throws Exception {
        Instant echeance = enveloppes.base().queryForObject("SELECT expire_le FROM enveloppe WHERE id = ?::uuid", java.sql.Timestamp.class,
                enveloppes.enveloppe()).toInstant();
        long attente = echeance.toEpochMilli() - System.currentTimeMillis() + 100;
        if (attente > 0) {
            Thread.sleep(attente);
        }
        expiration.executer();
        expiration.executer();
    }

    @Quand("la plateforme expire les enveloppes échues")
    public void expirerMaintenant() {
        expiration.executer();
    }
}
