package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/**
 * Console des services de confiance (VS-155, VS-161, VS-164, VS-174, VS-182) : référentiels, recherche de certificat,
 * supervision du site et consultation du journal, par le connecteur interne en mTLS.
 */
public class EtapesConsole {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ConsignerOperation consigner;

    @Autowired
    ConnecteurPublic connecteurPublic;

    @Autowired
    ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal ancrages;

    @Value("${local.server.port}")
    int portInterne;

    private Reponse reponse;
    private BigInteger numero;
    private final List<Long> consignees = new ArrayList<>();

    private EnregistrementDEssai client() throws Exception {
        return new EnregistrementDEssai(portInterne);
    }

    private JsonNode valeur(String code) {
        for (JsonNode v : reponse.corps()) {
            if (code.equals(v.path("code").asString())) {
                return v;
            }
        }
        return null;
    }

    private JsonNode autorite(String code) {
        for (JsonNode a : reponse.corps().get("autorites")) {
            if (code.equals(a.path("code").asString())) {
                return a;
            }
        }
        throw new AssertionError("Autorité absente : " + code);
    }

    @Alors("la console reçoit le statut {int} et le code {string}")
    public void refus(int statut, String code) {
        assertThat(reponse.statut()).isEqualTo(statut);
        assertThat(reponse.texte("code")).isEqualTo(code);
    }

    @Quand("la console lit le référentiel {string}")
    public void lireReferentiel(String type) throws Exception {
        reponse = client().lire("/interne/v1/referentiels/" + type);
    }

    @Etantdonné("l'état de service {string} est ajouté au référentiel en base")
    public void ajouterEtat(String code) {
        jdbc.update("insert into etat_service_confiance (code, libelle_fr, libelle_en, tonalite, ordre, actif) "
                + "values (?, 'Essai BDD', 'BDD test', 'neutre', 990, true) on conflict (code) do update set actif = true", code);
    }

    @Quand("l'état de service {string} est désactivé en base")
    public void desactiverEtat(String code) {
        jdbc.update("update etat_service_confiance set actif = false where code = ?", code);
    }

    @Alors("la valeur {string} porte le code CRL {int} et exige la date de compromission")
    public void exigeDate(String code, int codeCrl) {
        JsonNode attributs = valeur(code).get("attributs");
        assertThat(attributs.get("codeCrl").asInt()).isEqualTo(codeCrl);
        assertThat(attributs.get("exigeDateCompromission").asBoolean()).isTrue();
    }

    @Alors("la valeur {string} porte le code CRL {int} et n'exige pas la date de compromission")
    public void nExigePasDate(String code, int codeCrl) {
        JsonNode attributs = valeur(code).get("attributs");
        assertThat(attributs.get("codeCrl").asInt()).isEqualTo(codeCrl);
        assertThat(attributs.get("exigeDateCompromission").asBoolean()).isFalse();
    }

    @Alors("chaque valeur a un libellé et une description en français et en anglais")
    public void bilingue() {
        assertThat(reponse.corps().size()).isPositive();
        for (JsonNode v : reponse.corps()) {
            assertThat(v.get("libelles").get("fr").asString()).isNotBlank();
            assertThat(v.get("libelles").get("en").asString()).isNotBlank();
            assertThat(v.get("attributs").get("descriptionFr").asString()).isNotBlank();
            assertThat(v.get("attributs").get("descriptionEn").asString()).isNotBlank();
        }
    }

    @Alors("la valeur {string} est servie")
    public void servie(String code) {
        assertThat(reponse.statut()).isEqualTo(200);
        assertThat(valeur(code)).isNotNull();
    }

    @Alors("la valeur {string} n'est plus servie")
    public void plusServie(String code) {
        assertThat(reponse.statut()).isEqualTo(200);
        assertThat(valeur(code)).isNull();
    }

    @Etantdonné("un cachet {string} demandé par {string} et approuvé par {string}")
    public void cachetApprouve(String sujet, String demandeur, String approbateur) throws Exception {
        KeyPair cle = EnregistrementDEssai.paire();
        EnregistrementDEssai ra = client();
        Reponse depot = ra.deposer(EnregistrementDEssai.depot("cachet-organisation", sujet, EnregistrementDEssai.demande(cle, cle),
                demandeur));
        numero = new BigInteger(ra.approuver(depot.texte("id"), approbateur).texte("numero"), 16);
    }

    @Quand("la console cherche ce certificat par son numéro en majuscules séparé par deux-points")
    public void chercherCeCertificat() throws Exception {
        chercher(HexFormat.ofDelimiter(":").withUpperCase().formatHex(numero.toByteArray()));
    }

    @Quand("la console cherche le certificat {string}")
    public void chercher(String numeroLu) throws Exception {
        reponse = client().lire("/interne/v1/certificats/" + numeroLu);
    }

    @Alors("la console trouve ce certificat à l'état {string} pour le titulaire {string}")
    public void trouve(String etat, String titulaire) {
        assertThat(reponse.statut()).isEqualTo(200);
        JsonNode c = reponse.corps().get(0);
        assertThat(c.get("numero").asString()).isEqualTo(numero.toString(16));
        assertThat(c.get("etat").asString()).isEqualTo(etat);
        assertThat(c.get("titulaire").asString()).isEqualTo(titulaire);
    }

    @Etantdonné("une demande adressée à la TSA")
    public void demandeTsa() throws Exception {
        HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + connecteurPublic.port() + "/tsa"))
                .header("Content-Type", "application/timestamp-query")
                .POST(HttpRequest.BodyPublishers.ofByteArray("demande BDD".getBytes(StandardCharsets.UTF_8))).build(),
                HttpResponse.BodyHandlers.ofByteArray());
    }

    @Quand("la console lit la supervision du site")
    public void superviser() throws Exception {
        reponse = client().lire("/interne/v1/supervision");
        assertThat(reponse.statut()).isEqualTo(200);
    }

    @Alors("VinaSign Time est à l'état {string} avec {int} sources NTS retenues sur {int}")
    public void etatHorodatage(String etat, int retenues, int total) {
        JsonNode h = reponse.corps().get("horodatage");
        assertThat(h.get("etat").asString()).isEqualTo(etat);
        assertThat(h.get("sourcesRetenues").asInt()).isEqualTo(retenues);
        assertThat(h.get("sourcesTotal").asInt()).isEqualTo(total);
    }

    @Alors("la fenêtre {string} compte au moins une demande et donne un p95")
    public void fenetre(String fenetre) {
        JsonNode h = reponse.corps().get("horodatage");
        assertThat(h.get("fenetre").asString()).isEqualTo(fenetre);
        assertThat(h.get("demandesFenetre").asLong()).isPositive();
        assertThat(h.get("p95Ms").isNumber()).isTrue();
    }

    @Alors("la source {string} est {string} en {string}")
    public void source(String nom, String etat, String protocole) {
        boolean vue = false;
        for (JsonNode s : reponse.corps().get("sources")) {
            if (nom.equals(s.get("nom").asString())) {
                assertThat(s.get("etat").asString()).isEqualTo(etat);
                assertThat(s.get("protocole").asString()).isEqualTo(protocole);
                vue = true;
            }
        }
        assertThat(vue).as(nom).isTrue();
    }

    @Alors("l'autorité {string} est {string}")
    public void etatAutorite(String code, String etat) {
        JsonNode a = autorite(code);
        assertThat(a.get("etat").asString()).isEqualTo(etat);
        assertThat(a.get("emplacementCle").asString()).isNotBlank();
    }

    @Etantdonné("le service a consigné {int} opérations {string}")
    public void consignerPlusieurs(int nombre, String operation) {
        consignees.clear();
        for (int i = 0; i < nombre; i++) {
            consignees.add(consigner.consigner(new CodeOperation(operation), new Reference("systeme"), new Reference("certificat:bd" + i),
                    new Details(Map.of("source", "bdd"))).rang());
        }
    }

    @Quand("la console lit les entrées {string} du jour, {int} par page")
    public void lireEntrees(String operation, int limite) throws Exception {
        LocalDate jour = LocalDate.now(ZoneOffset.UTC);
        long apres = consignees.get(consignees.size() - 1) + 1;
        reponse = client().lire("/interne/v1/journal/entrees?operation=" + operation + "&du=" + jour + "&au=" + jour
                + "&avant=" + apres + "&limite=" + limite);
        assertThat(reponse.statut()).isEqualTo(200);
    }

    @Alors("la page donne les {int} dernières entrées consignées, la plus récente en tête")
    public void derniereEntrees(int nombre) {
        JsonNode entrees = reponse.corps().get("entrees");
        assertThat(entrees).hasSize(nombre);
        for (int i = 0; i < nombre; i++) {
            assertThat(entrees.get(i).get("rang").asLong()).isEqualTo(consignees.get(consignees.size() - 1 - i));
        }
    }

    @Alors("la page suivante commence par la première entrée consignée")
    public void pageSuivante() throws Exception {
        long suivant = reponse.corps().get("suivant").asLong();
        Reponse suite = client().lire("/interne/v1/journal/entrees?operation=certificat-emis&avant=" + suivant + "&limite=1");
        assertThat(suite.corps().get("entrees").get(0).get("rang").asLong()).isEqualTo(consignees.get(0));
    }

    @Quand("la console lit les entrées avec le filtre {string}")
    public void filtre(String filtre) throws Exception {
        reponse = client().lire("/interne/v1/journal/entrees?" + filtre);
    }

    @Quand("la console vérifie le journal")
    public void verifier() throws Exception {
        reponse = client().lire("/interne/v1/journal/verification");
    }

    @Alors("le journal est intègre et son dernier ancrage est l'instant du dernier jeton conservé")
    public void dernierAncrage() {
        assertThat(reponse.corps().get("integre").asBoolean()).isTrue();
        assertThat(java.time.Instant.parse(reponse.corps().get("dernierAncrage").asString()))
                .isEqualTo(ancrages.dernier().orElseThrow().jeton().instant());
    }
}
