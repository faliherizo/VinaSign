package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.support.InvitationsCapturees;
import tools.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Le signataire agit sur l'enveloppe (AgirCommeSignataire) : il ouvre le lien reçu dans son invitation (captée comme le
 * ferait le contexte des notifications), consent, lit le document, remplit ses champs, signe ou refuse.
 */
public class EtapesEnveloppeSignataire {

    /** Valeur saisie dans les champs de texte : le document final doit la porter. */
    static final String TEXTE_SAISI = "Infirmière clinicienne";

    @Autowired
    EtapesEnveloppe enveloppes;

    @Autowired
    EtapesEnveloppeDocument documents;

    @Autowired
    Api api;

    /** Accès direct : Api est un mandataire de portée scénario, ses champs ne se lisent pas à travers lui. */
    @Autowired
    tools.jackson.databind.ObjectMapper json;

    @Autowired
    InvitationsCapturees invitations;

    private final Map<String, String> sessions = new HashMap<>();
    private final Map<String, String> consentements = new HashMap<>();
    private final Map<String, String> liens = new HashMap<>();
    /** Nom tapé par chaque signataire qui a signé au clavier. */
    final Map<String, String> nomsTapes = new HashMap<>();
    private byte[] lu;

    private MockHttpServletResponse signataire(MockHttpServletRequestBuilder requete, String nom, Object corps) throws Exception {
        MockHttpServletRequestBuilder r = requete.header("X-Session-Signataire", sessions.get(nom));
        if (corps != null) {
            r = r.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps));
        }
        return api.executer(r);
    }

    String jeton(String nom) {
        return sessions.get(nom);
    }

    byte[] lu() {
        return lu;
    }

    private List<Map<String, String>> invitationsRecues() {
        return invitations.pour(enveloppes.enveloppe());
    }

    /** Lien de l'invitation adressée à ce signataire. */
    private String lien(String nom) {
        String id = enveloppes.signataires.get(nom);
        return invitationsRecues().stream().filter(a -> id.equals(a.get("signataire"))).map(a -> a.get("jeton")).findFirst()
                .orElseThrow(() -> new AssertionError(nom + " n'a reçu aucune invitation"));
    }

    private boolean estInvite(String nom) {
        String id = enveloppes.signataires.get(nom);
        return invitationsRecues().stream().anyMatch(a -> id.equals(a.get("signataire")));
    }

    private static String png() throws Exception {
        BufferedImage image = new BufferedImage(200, 60, BufferedImage.TYPE_INT_ARGB);
        image.getGraphics().drawLine(10, 30, 190, 30);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ImageIO.write(image, "png", o);
        return Base64.getEncoder().encodeToString(o.toByteArray());
    }

    private MockHttpServletResponse ouvrir(String lien) throws Exception {
        return api.executer(post("/api/v1/signataire/ouverture").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("jeton", lien))));
    }

    // ---------------------------------------------------------------- préparation d'une enveloppe à signer

    @Etantdonné("{string} a envoyé une enveloppe à signer par {string} puis {string}, avec leurs champs")
    public void enveloppeASigner(String acteur, String premier, String second) throws Exception {
        enveloppes.enveloppeCreee(acteur, "document");
        enveloppes.designes(acteur, premier + ", " + second);
        documents.depotConfirme(acteur, 2);
        List<Map<String, String>> champs = List.of(
                Map.of("signataire", premier, "type", "signature", "libelle", "Signature de " + premier, "page", "2"),
                Map.of("signataire", premier, "type", "texte", "libelle", "Titre du poste", "page", "1"),
                Map.of("signataire", second, "type", "date", "libelle", "Date", "page", "2"));
        documents.places(acteur, champs);
        enveloppes.envoyee(acteur);
    }

    @Etantdonné("{string} a envoyé une enveloppe à signer par {string}, sans champ placé")
    public void enveloppeSansChamp(String acteur, String nom) throws Exception {
        enveloppes.enveloppeCreee(acteur, "document");
        enveloppes.designes(acteur, nom);
        documents.depotConfirme(acteur, 2);
        enveloppes.envoyee(acteur);
    }

    // ---------------------------------------------------------------- ouverture et lecture

    @Quand("{string} ouvre le lien de son invitation à signer")
    public void ouvrirInvitation(String nom) throws Exception {
        String lien = lien(nom);
        liens.put(nom, lien);
        MockHttpServletResponse r = ouvrir(lien);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        JsonNode corps = enveloppes.corps(r);
        sessions.put(nom, corps.get("jetonSession").asString());
        consentements.put(nom, corps.get("versionConsentement").asString());
    }

    @Quand("{string} consent à signer électroniquement")
    public void consentir(String nom) throws Exception {
        MockHttpServletResponse r = signataire(post("/api/v1/signataire/consentement"), nom, Map.of("version", consentements.get(nom)));
        assertThat(r.getStatus()).as(r.getContentAsString()).isBetween(200, 299);
    }

    @Quand("{string} lit le document à signer")
    public void lire(String nom) throws Exception {
        lu = signataire(get("/api/v1/signataire/document"), nom, null).getContentAsByteArray();
    }

    @Alors("le document lu par le signataire est celui que l'application a déposé")
    public void documentLu() {
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(lu).isEqualTo(documents.fichierDepose());
    }

    private JsonNode champs(String nom) throws Exception {
        MockHttpServletResponse r = signataire(get("/api/v1/signataire/champs"), nom, null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return enveloppes.corps(r);
    }

    @Alors("{string} ne voit que ses champs, dont {string}")
    public void sesChamps(String nom, String libelle) throws Exception {
        JsonNode champs = champs(nom);
        assertThat(champs.findValuesAsString("signataire")).containsOnly(enveloppes.signataires.get(nom));
        assertThat(champs.findValuesAsString("libelle")).contains(libelle);
    }

    @Alors("{string} se voit poser une zone de signature à son nom sur la dernière page")
    public void zoneParDefaut(String nom) throws Exception {
        String signature = enveloppes.codeExistant("type-champ", "signature");
        JsonNode zone = null;
        for (JsonNode c : champs(nom)) {
            if (c.get("type").asString().equals(signature)) {
                zone = c;
            }
        }
        assertThat(zone).as("zone de signature posée à l'envoi").isNotNull();
        assertThat(zone.get("page").asInt()).isEqualTo(2);
        assertThat(zone.get("libelle").asString()).endsWith(nom);
    }

    // ---------------------------------------------------------------- signature

    /** Valeur de chaque champ à saisir, selon son mode de saisie lu au référentiel ; les zones de signature se remplissent en signant. */
    private Map<String, String> valeurs(String nom, String libelleOmis) throws Exception {
        Map<String, String> saisie = new HashMap<>();
        enveloppes.valeurs("type-champ").forEach(v -> saisie.put(v.get("code").asString(), v.path("attributs").path("saisie").asString()));
        Map<String, String> valeurs = new HashMap<>();
        for (JsonNode c : champs(nom)) {
            if (c.get("libelle").asString().equals(libelleOmis)) {
                continue;
            }
            switch (saisie.getOrDefault(c.get("type").asString(), "")) {
                case "date" -> valeurs.put(c.get("id").asString(), LocalDate.now().toString());
                case "case" -> valeurs.put(c.get("id").asString(), "true");
                case "texte" -> valeurs.put(c.get("id").asString(), TEXTE_SAISI);
                default -> { }
            }
        }
        return valeurs;
    }

    @Quand("{string} signe en dessinant et en remplissant ses champs")
    public void signerDessin(String nom) throws Exception {
        signataire(post("/api/v1/signataire/signature"), nom, Map.of("image", png(), "valeurs", valeurs(nom, null)));
    }

    @Quand("{string} signe en tapant son nom et en remplissant ses champs")
    public void signerClavier(String nom) throws Exception {
        String tape = nom + " Tremblay";
        nomsTapes.put(nom, tape);
        signataire(post("/api/v1/signataire/signature"), nom, Map.of("nomSaisi", tape, "valeurs", valeurs(nom, null)));
    }

    @Quand("{string} signe en laissant vide le champ {string}")
    public void signerIncomplet(String nom, String libelle) throws Exception {
        signataire(post("/api/v1/signataire/signature"), nom, Map.of("image", png(), "valeurs", valeurs(nom, libelle)));
    }

    @Quand("{string} soumet une signature mal formée : {string}")
    public void signatureMalFormee(String nom, String defaut) throws Exception {
        Map<String, Object> corps = switch (defaut) {
            case "ni dessin ni nom" -> Map.of();
            case "dessin et nom à la fois" -> Map.of("image", png(), "nomSaisi", nom);
            case "image qui n'est pas un PNG" -> Map.of("image", Base64.getEncoder().encodeToString("pas une image".getBytes(StandardCharsets.UTF_8)));
            case "valeur d'un champ étranger" -> Map.of("nomSaisi", nom, "valeurs", Map.of(UUID.randomUUID().toString(), "x"));
            default -> throw new IllegalArgumentException("Défaut inconnu du scénario : " + defaut);
        };
        signataire(post("/api/v1/signataire/signature"), nom, corps);
    }

    @Etantdonné("{string} a signé l'enveloppe en dessinant")
    public void aSigneDessin(String nom) throws Exception {
        ouvrirInvitation(nom);
        consentir(nom);
        signerDessin(nom);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(204);
    }

    @Etantdonné("{string} a signé l'enveloppe en tapant son nom")
    public void aSigneClavier(String nom) throws Exception {
        ouvrirInvitation(nom);
        consentir(nom);
        signerClavier(nom);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(204);
    }

    @Quand("{string} refuse de signer, pour un motif du référentiel")
    public void refuser(String nom) throws Exception {
        signataire(post("/api/v1/signataire/refus"), nom, Map.of("motif", enveloppes.code("motif-refus",
                v -> !"true".equals(v.path("attributs").path("precisionRequise").asString()))));
    }

    @Quand("on demande le document à signer sans session de signataire")
    public void sansSession() throws Exception {
        api.executer(get("/api/v1/signataire/document"));
    }

    // ---------------------------------------------------------------- conséquences

    @Alors("{string} est invité à signer à son tour")
    public void invite(String nom) {
        assertThat(estInvite(nom)).isTrue();
    }

    @Alors("{string} n'est pas invité à signer")
    public void pasInvite(String nom) {
        assertThat(estInvite(nom)).isFalse();
    }

    @Alors("le lien d'invitation de {string} ne s'ouvre plus")
    public void lienPerime(String nom) throws Exception {
        assertThat(ouvrir(liens.get(nom)).getStatus()).isEqualTo(410);
    }

    @Alors("tous les signataires de l'enveloppe ont signé")
    public void tousSigne() throws Exception {
        JsonNode s = enveloppes.consulter().get("signataires");
        assertThat(s.findValuesAsString("statut")).hasSize(enveloppes.signataires.size()).containsOnly("signe");
    }

    @Alors("les signatures de l'enveloppe sont consignées dans l'ordre comme {string}")
    public void modes(String modes) {
        assertThat(enveloppes.base().queryForList("SELECT mode FROM signature_signataire WHERE enveloppe_id = ?::uuid ORDER BY signe_le",
                String.class, enveloppes.enveloppe())).containsExactly(modes.split(",\\s*"));
    }
}
