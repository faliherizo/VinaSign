package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsulterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations.OperationInconnue;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerificationChaine;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
            long micro = ChronoUnit.MICROS.between(Instant.EPOCH, Instant.parse(e.get("instant").asText()));
            Map<String, String> details = new TreeMap<>();
            e.get("details").fields().forEachRemaining(d -> details.put(d.getKey(), d.getValue().asText()));
            String canonique = String.join("|", e.get("rang").asText(), Long.toString(micro), e.get("operation").asText(),
                    e.get("acteur").asText(), e.get("objet").asText(),
                    String.join(";", details.entrySet().stream().map(d -> d.getKey() + "=" + d.getValue()).toList()),
                    e.get("precedente").asText());
            String empreinte = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonique.getBytes(StandardCharsets.UTF_8)));
            assertThat(empreinte).isEqualTo(e.get("empreinte").asText());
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

    @Alors("l'opération est refusée sans recopier la valeur {string}")
    public void refuseeSansRecopie(String valeur) {
        assertThat(echec).isInstanceOf(IllegalArgumentException.class).hasMessageNotContaining(valeur);
    }
}
