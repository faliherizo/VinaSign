package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.AncrerJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Ancrage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.VerificateurIndependant;
import java.util.Optional;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsulterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations.OperationInconnue;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerificationChaine;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;

public class EtapesJournal {

    @Autowired
    ConsignerOperation consigner;

    @Autowired
    ConsulterJournal consulter;

    @Autowired
    JournalOperations journal;

    @Autowired
    JdbcTemplate jdbc;

    @Value("${local.server.port}")
    int portInterne;

    private Empreinte ancienneTete;
    private Entree entree;
    private Throwable echec;
    private VerificationChaine verification;
    private JsonNode export;
    private JsonNode verdict;
    private Ancrage ancrage;
    private Optional<Ancrage> nouvelAncrage;

    @Autowired
    AncrerJournal ancrer;

    @Autowired
    AncragesJournal ancrages;

    @Etantdonné("la tête actuelle du journal")
    public void teteActuelle() {
        ancienneTete = consulter.verifierTout().tete();
    }

    @Etantdonné("le service a consigné l'opération {string} sur {string} par {string}")
    @Quand("le service consigne l'opération {string} sur {string} par {string}")
    public void consigner(String operation, String objet, String acteur) {
        echec = catchThrowable(() -> entree = consigner.consigner(new CodeOperation(operation), new Reference(acteur),
                new Reference(objet), new Details(Map.of("source", "bdd"))));
    }

    @Etantdonné("l'opération {string} est ajoutée au référentiel en base")
    public void ajouterAuReferentiel(String code) {
        jdbc.update("insert into type_operation_confiance (code, libelle_fr, libelle_en, ordre) values (?, ?, ?, ?) "
                + "on conflict do nothing", code, "Essai BDD", "BDD test", 990);
    }

    @Quand("un extrait contenant cette entrée est altéré")
    public void alterer() {
        List<Entree> extrait = new ArrayList<>(consulter.extrait(entree.rang(), 1).entrees());
        Entree e = extrait.get(0);
        extrait.set(0, new Entree(e.rang(), e.instant(), e.operation(), new Reference("systeme"), e.objet(), e.details(),
                e.precedente(), e.empreinte()));
        verification = VerificationChaine.extrait(extrait);
    }

    @Quand("quelqu'un tente de modifier cette entrée en base")
    public void modifierEnBase() {
        echec = catchThrowable(() -> jdbc.update("update journal_operation set objet = 'certificat:ff' where rang = ?", entree.rang()));
    }

    @Quand("l'auditeur exporte le journal depuis cette entrée")
    public void exporter() throws Exception {
        long depuis = entree.rang();
        consigner("certificat-emis", "certificat:0d", "systeme");
        HttpResponse<String> reponse = ServiceEssai.CERTIFICATS.client(ServiceEssai.CERTIFICATS.autorise).send(
                HttpRequest.newBuilder(URI.create("https://localhost:" + portInterne + "/interne/v1/journal?depuis="
                        + depuis + "&limite=2")).build(), HttpResponse.BodyHandlers.ofString());
        export = new ObjectMapper().readTree(reponse.body());
    }

    @Alors("l'entrée est liée à l'ancienne tête")
    public void lieeALAncienneTete() {
        assertThat(echec).isNull();
        assertThat(entree.precedente()).isEqualTo(ancienneTete);
    }

    @Alors("le journal entier est vérifié intègre")
    public void journalIntegre() {
        VerificationChaine tout = consulter.verifierTout();
        assertThat(tout.integre()).isTrue();
        assertThat(tout.tete()).isEqualTo(journal.derniere().orElseThrow().empreinte());
    }

    @Alors("la vérification de l'extrait signale une rupture au rang de cette entrée")
    public void rupture() {
        assertThat(verification.integre()).isFalse();
        assertThat(verification.rupture()).hasValue(entree.rang());
    }

    @Alors("la base refuse : ajout seulement")
    public void refusBase() {
        assertThat(echec).hasMessageContaining("ajout seulement");
        assertThat(journal.lire(entree.rang(), 1)).containsExactly(entree);
    }

    @Alors("chaque empreinte de l'export se recalcule depuis sa forme canonique")
    public void recalcul() throws Exception {
        assertThat(export.get("entrees")).hasSize(2);
        for (JsonNode e : export.get("entrees")) {
            long micro = ChronoUnit.MICROS.between(Instant.EPOCH, Instant.parse(e.get("instant").asString()));
            Map<String, String> details = new TreeMap<>();
            e.get("details").properties().forEach(d -> details.put(d.getKey(), d.getValue().asString()));
            String canonique = String.join("|", e.get("rang").asString(), Long.toString(micro), e.get("operation").asString(),
                    e.get("acteur").asString(), e.get("objet").asString(),
                    String.join(";", details.entrySet().stream().map(d -> d.getKey() + "=" + d.getValue()).toList()),
                    e.get("precedente").asString());
            String empreinte = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonique.getBytes(StandardCharsets.UTF_8)));
            assertThat(empreinte).isEqualTo(e.get("empreinte").asString());
        }
    }

    @Alors("l'opération est refusée comme inconnue du référentiel")
    public void inconnue() {
        assertThat(echec).isInstanceOf(OperationInconnue.class);
    }

    @Alors("l'entrée est consignée")
    public void consignee() {
        assertThat(echec).isNull();
        assertThat(journal.lire(entree.rang(), 1)).containsExactly(entree);
    }

    @Etantdonné("la tête du journal est ancrée par VinaSign Time")
    public void ancrer() {
        ancrage = ancrer.ancrer().orElseThrow();
    }

    @Quand("le service tente un nouvel ancrage")
    public void nouvelAncrage() {
        nouvelAncrage = ancrer.ancrer();
    }

    @Alors("aucun jeton n'est ajouté et le dernier ancrage reste celui de la tête")
    public void aucunJeton() {
        assertThat(nouvelAncrage).isEmpty();
        assertThat(ancrages.dernier()).hasValue(ancrage);
        assertThat(ancrage.tete()).isEqualTo(entree.empreinte());
    }

    @Quand("l'auditeur exporte le journal signé depuis cette entrée")
    public void exporterSigne() throws Exception {
        consigner.consigner(new CodeOperation("certificat-emis"), new Reference("systeme"), new Reference("certificat:0f"),
                new Details(Map.of("source", "bdd")));
        export = new ObjectMapper().readTree(interne("/interne/v1/journal?depuis=" + entree.rang() + "&limite=10", null));
    }

    @Alors("chaque jeton d'ancrage et le sceau se vérifient sans VinaSign")
    public void verificationHorsLigne() throws Exception {
        assertThat(export.get("format").asString()).isEqualTo("vinasign-journal-confiance/2");
        JsonNode a = export.get("ancrages").get(0);
        assertThat(a.get("rang").asLong()).isEqualTo(entree.rang());
        VerificateurIndependant.verifierJeton(a.get("jeton").asString(), entree.empreinte().hex(), export.get("certificatsTsa"),
                ServiceEssai.CERTIFICATS.ac.certificat());
        String sceau = VerificateurIndependant.sha256(VerificateurIndependant.formeSceau(export));
        VerificateurIndependant.verifierJeton(export.get("sceau").get("jeton").asString(), sceau, export.get("certificatsTsa"),
                ServiceEssai.CERTIFICATS.ac.certificat());
    }

    @Quand("l'auditeur dépose cet export pour vérification")
    public void deposer() throws Exception {
        verdict = new ObjectMapper().readTree(interne("/interne/v1/journal/export/verification", export.toString()));
    }

    @Quand("l'auditeur dépose cet export après avoir altéré l'entrée consignée")
    public void deposerAltere() throws Exception {
        verdict = new ObjectMapper().readTree(interne("/interne/v1/journal/export/verification",
                export.toString().replace("\"objet\":\"" + entree.objet().valeur() + "\"", "\"objet\":\"certificat:ff\"")));
    }

    @Alors("le verdict est {string}")
    public void verdict(String attendu) {
        assertThat(verdict.get("verdict").asString()).isEqualTo(attendu);
        assertThat(verdict.get("ancrages")).isNotEmpty().allSatisfy(c -> assertThat(c.get("valide").asBoolean()).isTrue());
    }

    @Alors("le verdict est une rupture au rang de cette entrée")
    public void verdictRupture() {
        assertThat(verdict.get("verdict").asString()).isEqualTo("rupture");
        assertThat(verdict.get("rupture").asLong()).isEqualTo(entree.rang());
    }

    /** GET si {@code corps} est nul, sinon POST JSON, sur le connecteur interne avec le certificat de la plateforme. */
    private String interne(String chemin, String corps) throws Exception {
        HttpRequest.Builder requete = HttpRequest.newBuilder(URI.create("https://localhost:" + portInterne + chemin));
        if (corps != null) {
            requete.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(corps));
        }
        HttpResponse<String> reponse = ServiceEssai.CERTIFICATS.client(ServiceEssai.CERTIFICATS.autorise).send(requete.build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(reponse.statusCode()).as(reponse.body()).isEqualTo(200);
        return reponse.body();
    }

    @Alors("l'opération est refusée sans recopier la valeur {string}")
    public void refuseeSansRecopie(String valeur) {
        assertThat(echec).isInstanceOf(IllegalArgumentException.class).hasMessageNotContaining(valeur);
    }
}
