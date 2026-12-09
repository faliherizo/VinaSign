package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.enveloppe.application.AncrerJournal;
import ca.vinaitsolution.vinasign.enveloppe.application.FinaliserEnveloppes;
import ca.vinaitsolution.vinasign.enveloppe.application.RenouvelerArchives;
import ca.vinaitsolution.vinasign.enveloppe.domain.ChaineScellee;
import ca.vinaitsolution.vinasign.support.StockageDeTest;
import com.fasterxml.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * Preuve : finalisation scellée (FinaliserEnveloppes), certificat de réalisation (ProduireCertificat), dossier de preuve
 * (ExporterPreuve), journal chaîné et son ancrage (VerifierJournal, AncrerJournal), archivage à long terme
 * (RenouvelerArchives). Les tâches de la plateforme sont déclenchées par le scénario, comme le ferait leur planification ;
 * les décisions sont relues par l'API, et l'état de la base seulement là où l'API ne l'expose pas.
 */
public class EtapesEnveloppePreuve {

    @Autowired
    EtapesEnveloppe enveloppes;

    @Autowired
    EtapesEnveloppeSignataire signataires;

    @Autowired
    Api api;

    /** Accès direct : Api est un mandataire de portée scénario, ses champs ne se lisent pas à travers lui. */
    @Autowired
    com.fasterxml.jackson.databind.ObjectMapper json;

    @Autowired
    FinaliserEnveloppes finalisation;

    @Autowired
    AncrerJournal ancrage;

    @Autowired
    RenouvelerArchives archivage;

    @Autowired
    MeterRegistry metriques;

    private byte[] finale;
    private byte[] certificat;
    private final Map<String, byte[]> dossier = new LinkedHashMap<>();
    private Optional<?> dernierAncrage;
    private double echecsAvant;

    private byte[] telecharger(String url) throws Exception {
        MockHttpServletResponse r = enveloppes.appel(enveloppes.createur(), get(url), null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return r.getContentAsByteArray();
    }

    private byte[] documentFinal() throws Exception {
        return telecharger("/api/v1/envelopes/" + enveloppes.enveloppe() + "/documents/" + enveloppes.codeExistant("nature-document", "final"));
    }

    private JsonNode verifierPubliquement(byte[] pdf) throws Exception {
        MockHttpServletResponse r = api.executer(post("/api/v1/verifications").contentType("application/pdf").content(pdf));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return enveloppes.corps(r);
    }

    private static String texte(byte[] pdf) throws Exception {
        try (PDDocument doc = PDDocument.load(pdf)) {
            return new PDFTextStripper().getText(doc);
        }
    }

    private static int sceaux(byte[] pdf) throws Exception {
        try (PDDocument doc = PDDocument.load(pdf)) {
            return doc.getSignatureDictionaries().size();
        }
    }

    // ---------------------------------------------------------------- finalisation (FinaliserEnveloppes)

    @Quand("la plateforme finalise les enveloppes")
    public void finaliser() {
        finalisation.executer();
    }

    @Etantdonné("{string} a envoyé une enveloppe signée par {string} puis {string}, puis finalisée")
    public void finalisee(String acteur, String premier, String second) throws Exception {
        signataires.enveloppeASigner(acteur, premier, second);
        signataires.aSigneDessin(premier);
        signataires.aSigneClavier(second);
        finaliser();
        enveloppes.statut("terminee");
    }

    @Alors("le document final porte un seul sceau, les valeurs saisies et le nom tapé par {string}")
    public void documentFinalCompose(String nom) throws Exception {
        finale = documentFinal();
        assertThat(sceaux(finale)).isEqualTo(1);
        String t = texte(finale);
        assertThat(t).contains(EtapesEnveloppeSignataire.TEXTE_SAISI).contains(signataires.nomsTapes.get(nom));
    }

    @Alors("la vérification publique dit le document final intègre")
    public void finalIntegre() throws Exception {
        assertThat(verifierPubliquement(documentFinal()).get("integre").asBoolean()).isTrue();
    }

    @Alors("chaque signataire de l'enveloppe reçoit par courriel la confirmation de la signature terminée")
    public void confirmations() {
        assertThat(enveloppes.base().queryForList("SELECT destinataire FROM courriel_sortant WHERE enveloppe_id = ?::uuid AND sujet LIKE 'Signature terminée%'",
                String.class, enveloppes.enveloppe())).containsExactlyInAnyOrderElementsOf(enveloppes.courriels.values());
    }

    @Alors("aucun document final n'existe pour l'enveloppe")
    public void pasDeFinal() throws Exception {
        MockHttpServletResponse r = enveloppes.appel(enveloppes.createur(), get("/api/v1/envelopes/" + enveloppes.enveloppe() + "/documents/"
                + enveloppes.codeExistant("nature-document", "final")), null);
        assertThat(enveloppes.corps(r).path("type").asText()).endsWith("/version-introuvable");
    }

    @Etantdonné("la finalisation de l'enveloppe a été interrompue après la composition du document final")
    public void interrompue() throws Exception {
        finale = documentFinal();
        enveloppes.base().update("UPDATE enveloppe SET statut = 'envoyee' WHERE id = ?::uuid", enveloppes.enveloppe());
    }

    @Alors("le document final est celui de la première finalisation, sans second scellement")
    public void memeFinal() throws Exception {
        assertThat(enveloppes.base().queryForObject("SELECT count(*) FROM version_document WHERE enveloppe_id = ?::uuid AND nature = 'final'",
                Integer.class, enveloppes.enveloppe())).isEqualTo(1);
        assertThat(documentFinal()).isEqualTo(finale);
    }

    // ---------------------------------------------------------------- certificat (ProduireCertificat)

    @Quand("{string} demande le certificat de réalisation de l'enveloppe")
    public void demanderCertificat(String acteur) throws Exception {
        MockHttpServletResponse r = enveloppes.appel(acteur, get("/api/v1/envelopes/" + enveloppes.enveloppe() + "/preuve/certificat"), null);
        certificat = r.getContentAsByteArray();
    }

    @Alors("le certificat est un PDF\\/A-2b conforme, scellé et vérifiable publiquement")
    public void certificatConforme() throws Exception {
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(sceaux(certificat)).isEqualTo(1);
        String rapport = StockageDeTest.rapportPdfA2b(certificat);
        assertThat(StockageDeTest.conformePdfA2b(rapport)).as(rapport.substring(0, Math.min(800, rapport.length()))).isTrue();
        assertThat(verifierPubliquement(certificat).get("integre").asBoolean()).isTrue();
    }

    @Alors("le certificat nomme {string} et {string} et l'empreinte du document final")
    public void certificatContenu(String premier, String second) throws Exception {
        // La mise en page coupe les longues valeurs (empreintes) : on compare le texte sans ses blancs.
        String t = texte(certificat).replaceAll("\\s+", "");
        assertThat(t).contains(premier).contains(second).contains(ChaineScellee.sha256(documentFinal()));
    }

    // ---------------------------------------------------------------- dossier de preuve (ExporterPreuve)

    @Quand("{string} exporte le dossier de preuve de l'enveloppe")
    public void exporter(String acteur) throws Exception {
        dossier.clear();
        MockHttpServletResponse r = enveloppes.appel(acteur, get("/api/v1/envelopes/" + enveloppes.enveloppe() + "/preuve/dossier"), null);
        if (r.getStatus() != 200) {
            return;
        }
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(r.getContentAsByteArray()))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                dossier.put(e.getName(), zip.readAllBytes());
            }
        }
    }

    @Alors("le dossier contient les documents original et final, le certificat, le journal et un manifeste signé")
    public void dossierComplet() throws Exception {
        assertThat(dossier.keySet()).contains("documents/original.pdf", "documents/final.pdf", "certificat.pdf", "journal.json", "LISEZMOI.txt",
                "manifeste.json", "manifeste.p7s");
        assertThat(dossier.get("documents/final.pdf")).isEqualTo(documentFinal());
    }

    @Alors("le manifeste du dossier donne l'empreinte de chaque fichier et sa signature se vérifie hors de VinaSign")
    public void manifeste() throws Exception {
        JsonNode m = json.readTree(dossier.get("manifeste.json"));
        m.fields().forEachRemaining(f -> assertThat(f.getValue().asText()).as(f.getKey()).isEqualTo(ChaineScellee.sha256(dossier.get(f.getKey()))));
        CMSSignedData cms = new CMSSignedData(new CMSProcessableByteArray(dossier.get("manifeste.json")), dossier.get("manifeste.p7s"));
        SignerInformation s = cms.getSignerInfos().getSigners().iterator().next();
        @SuppressWarnings("unchecked")
        X509CertificateHolder c = (X509CertificateHolder) cms.getCertificates().getMatches(s.getSID()).iterator().next();
        assertThat(s.verify(new JcaSimpleSignerInfoVerifierBuilder().build(c))).isTrue();
    }

    @Alors("le journal exporté dans le dossier se revérifie hors de la plateforme")
    public void journalExporte() throws Exception {
        JsonNode journal = json.readTree(dossier.get("journal.json"));
        List<ChaineScellee.Maillon> maillons = new ArrayList<>();
        journal.get("maillons").forEach(m -> maillons.add(new ChaineScellee.Maillon(m.get("sequence").asLong(), m.get("type").asText(),
                m.get("acteur").asText(), m.get("microsecondes").asLong(), m.get("donnees").asText(), m.get("empreintePrecedente").asText(),
                m.get("empreinte").asText())));
        assertThat(ChaineScellee.verifier(UUID.fromString(enveloppes.enveloppe()), maillons).integre()).isTrue();
    }

    @Alors("aucun dossier de preuve n'est rendu")
    public void aucunDossier() {
        assertThat(dossier).isEmpty();
    }

    // ---------------------------------------------------------------- journal et ancrage (VerifierJournal, AncrerJournal)

    @Etantdonné("{string} a créé une enveloppe en mode {string} et en a redéfini les signataires")
    public void journalise(String acteur, String mode) throws Exception {
        enveloppes.enveloppeCreee(acteur, mode);
        enveloppes.designes(acteur, "Alice");
        enveloppes.designes(acteur, "Alice | Tremblay");
    }

    private JsonNode integrite(String acteur) throws Exception {
        MockHttpServletResponse r = enveloppes.appel(acteur, get("/api/v1/envelopes/" + enveloppes.enveloppe() + "/preuve/integrite"), null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return enveloppes.corps(r);
    }

    @Quand("{string} vérifie l'intégrité du journal de l'enveloppe")
    public void verifierJournal(String acteur) throws Exception {
        enveloppes.appel(acteur, get("/api/v1/envelopes/" + enveloppes.enveloppe() + "/preuve/integrite"), null);
    }

    @Alors("le journal de l'enveloppe est intègre et pas encore ancré")
    public void integreSansAncrage() throws Exception {
        JsonNode i = integrite(enveloppes.createur());
        assertThat(i.get("integre").asBoolean()).isTrue();
        assertThat(i.hasNonNull("ancrage")).isFalse();
    }

    @Quand("la plateforme ancre le journal des enveloppes")
    public void ancrer() {
        dernierAncrage = ancrage.executer();
    }

    @Alors("le journal de l'enveloppe est intègre et couvert par un ancrage intact")
    public void integreAncre() throws Exception {
        assertThat(dernierAncrage).isPresent();
        JsonNode i = integrite(enveloppes.createur());
        assertThat(i.get("integre").asBoolean()).as(i.toString()).isTrue();
        assertThat(i.get("ancrage").get("integre").asBoolean()).isTrue();
    }

    @Alors("un nouvel ancrage n'a rien à ancrer")
    public void rienAAncrer() {
        assertThat(ancrage.executer()).isEmpty();
    }

    @Alors("même le propriétaire de la base ne peut ni modifier ni supprimer un événement du journal, ni un ancrage")
    public void ajoutSeul() {
        JdbcTemplate base = enveloppes.base();
        String id = enveloppes.enveloppe();
        assertThatThrownBy(() -> base.update("UPDATE evenement_enveloppe SET acteur = 'intrus' WHERE enveloppe_id = ?::uuid", id))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> base.update("DELETE FROM evenement_enveloppe WHERE enveloppe_id = ?::uuid", id))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> base.update("DELETE FROM ancrage_journal")).isInstanceOf(DataAccessException.class);
    }

    /** Accès direct à la base, déclencheur d'ajout seul désactivé : ce que ferait un attaquant qui contourne l'application. */
    private void horsApplication(String sql) {
        JdbcTemplate base = enveloppes.base();
        base.execute("ALTER TABLE evenement_enveloppe DISABLE TRIGGER tg_journal_ajout_seul");
        try {
            base.execute(sql);
        } finally {
            base.execute("ALTER TABLE evenement_enveloppe ENABLE TRIGGER tg_journal_ajout_seul");
        }
    }

    @Quand("l'acteur du deuxième événement du journal est falsifié directement en base")
    public void falsifier() {
        horsApplication("UPDATE evenement_enveloppe SET acteur = 'intrus' WHERE enveloppe_id = '%s' AND sequence = 2"
                .formatted(UUID.fromString(enveloppes.enveloppe())));
    }

    @Quand("la chaîne d'empreintes du journal est recalculée après la falsification")
    public void recalculer() {
        UUID id = UUID.fromString(enveloppes.enveloppe());
        horsApplication(("DO $$ DECLARE r RECORD; prec CHAR(64); BEGIN "
                + "SELECT empreinte INTO prec FROM evenement_enveloppe WHERE enveloppe_id = '%s' AND sequence = 1; "
                + "FOR r IN SELECT * FROM evenement_enveloppe WHERE enveloppe_id = '%s' AND sequence >= 2 ORDER BY sequence LOOP "
                + "UPDATE evenement_enveloppe SET empreinte_precedente = prec, "
                + "empreinte = journal_empreinte(prec, r.enveloppe_id, r.sequence, r.type, r.acteur, r.survenu_le, r.donnees) WHERE id = r.id; "
                + "SELECT empreinte INTO prec FROM evenement_enveloppe WHERE id = r.id; END LOOP; END $$").formatted(id, id));
    }

    @Alors("la vérification du journal le dit altéré, rompu au maillon {int}")
    public void rompu(int maillon) throws Exception {
        JsonNode i = integrite(enveloppes.createur());
        assertThat(i.get("integre").asBoolean()).isFalse();
        assertThat(i.get("rupture").asLong()).isEqualTo(maillon);
    }

    @Alors("la chaîne paraît cohérente mais l'ancrage signé trahit l'altération")
    public void trahi() throws Exception {
        JsonNode i = integrite(enveloppes.createur());
        assertThat(i.hasNonNull("rupture")).isFalse();
        assertThat(i.get("ancrage").get("integre").asBoolean()).isFalse();
        assertThat(i.get("integre").asBoolean()).isFalse();
    }

    // ---------------------------------------------------------------- archivage (RenouvelerArchives)

    private static final String ARCHIVE_DU_FINAL = "SELECT count(*) FROM archive_document a JOIN version_document v ON v.enveloppe_id = a.enveloppe_id "
            + "AND v.nature = 'final' AND v.cle_objet = a.cle_objet AND v.sha256 = a.sha256 WHERE a.enveloppe_id = ?::uuid AND a.echeance IS NULL";

    private int archives() {
        return enveloppes.base().queryForObject("SELECT count(*) FROM archive_document WHERE enveloppe_id = ?::uuid", Integer.class, enveloppes.enveloppe());
    }

    @Quand("la plateforme évalue les archives jusqu'à atteindre celle de l'enveloppe")
    public void evaluer() {
        // Chaque passage traite un lot : les enveloppes des scénarios précédents peuvent passer avant celle-ci.
        for (int i = 0; i < 50 && enveloppes.base().queryForObject(ARCHIVE_DU_FINAL, Integer.class, enveloppes.enveloppe()) == 0; i++) {
            archivage.executer();
        }
    }

    @Alors("le document final devient le premier état archivé, sans échéance de renouvellement")
    public void premierEtat() {
        assertThat(enveloppes.base().queryForObject(ARCHIVE_DU_FINAL, Integer.class, enveloppes.enveloppe())).isEqualTo(1);
    }

    @Alors("une nouvelle évaluation des archives ne l'archive pas une seconde fois")
    public void uneFois() {
        archivage.executer();
        assertThat(archives()).isEqualTo(1);
    }

    @Etantdonné("l'archive de l'enveloppe arrive à échéance de renouvellement")
    public void echeance() {
        enveloppes.base().update("UPDATE archive_document SET echeance = now() WHERE enveloppe_id = ?::uuid", enveloppes.enveloppe());
        echecsAvant = metriques.counter("vinasign.archivage.echecs").count();
    }

    @Quand("la plateforme renouvelle les archives sans autorité d'horodatage configurée")
    public void renouveler() {
        archivage.executer();
    }

    @Alors("l'échec du renouvellement est signalé et aucun nouvel état n'est conservé")
    public void echecSignale() {
        assertThat(metriques.counter("vinasign.archivage.echecs").count()).isGreaterThan(echecsAvant);
        assertThat(archives()).isEqualTo(1);
    }

    @Alors("le contenu du dossier est lisible comme texte d'aide à la vérification")
    public void lisezmoi() {
        assertThat(new String(dossier.get("LISEZMOI.txt"), StandardCharsets.UTF_8)).contains("openssl cms -verify");
    }
}
