package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.AncrerJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal.AncrageDejaFait;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Ancrage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * VS-155 sur PostgreSQL et VinaSign Time réel (clé de la TSA dans SoftHSM2) : ancrage sans doublon, jetons conservés en
 * ajout seulement, export signé vérifié par un auditeur sans VinaSign, puis vérifié par la route « vérifier un export ».
 * La base est partagée : chaque essai raisonne sur ce qu'il consigne.
 */
class AncrageIntegreTest extends ServiceEssai {

    private static final String VERIFICATION = "/interne/v1/journal/export/verification";

    @Autowired
    AncrerJournal ancrer;

    @Autowired
    AncragesJournal ancrages;

    @Autowired
    ConsignerOperation consigner;

    @Autowired
    JournalOperations journal;

    @Autowired
    JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();

    private Entree consigner() {
        return consigner.consigner(new CodeOperation("certificat-emis"), new Reference("client:plateforme"),
                new Reference("certificat:" + Long.toHexString(System.nanoTime())), new Details(Map.of("profil", "cachet")));
    }

    private HttpResponse<String> deposer(String corps) throws Exception {
        return CERTIFICATS.client(CERTIFICATS.autorise).send(HttpRequest.newBuilder(URI.create("https://localhost:" + portInterne + VERIFICATION))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(corps)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void la_tete_est_ancree_une_fois_le_jeton_conserve_et_l_ancrage_consigne() throws Exception {
        Entree tete = consigner();
        Ancrage a = ancrer.ancrer().orElseThrow();
        assertThat(a.rang()).isEqualTo(tete.rang());
        assertThat(a.tete()).isEqualTo(tete.empreinte());
        assertThat(ancrages.dernier()).hasValue(a);
        assertThat(ancrages.entre(a.rang(), a.rang())).containsExactly(a);
        Entree consignation = journal.derniere().orElseThrow();
        assertThat(consignation.operation().valeur()).isEqualTo("journal-ancre");
        assertThat(consignation.details().valeur("rang")).isEqualTo(Long.toString(a.rang()));
        assertThat(ancrer.ancrer()).as("la tête n'a pas bougé : sa seule consignation ne compte pas").isEmpty();
        assertThatThrownBy(() -> ancrages.ajouter(a)).isInstanceOf(AncrageDejaFait.class);

        JsonNode integrite = json.readTree(interne("/interne/v1/journal/verification").body());
        assertThat(Instant.parse(integrite.get("dernierAncrage").asString())).isEqualTo(a.jeton().instant());
    }

    @Test
    void la_base_refuse_de_modifier_supprimer_ou_vider_les_ancrages() {
        consigner();
        long rang = ancrer.ancrer().orElseThrow().rang();
        assertThatThrownBy(() -> jdbc.update("update ancrage_journal set tete = ? where rang = ?", "0".repeat(64), rang))
                .hasMessageContaining("ajout seulement");
        assertThatThrownBy(() -> jdbc.update("delete from ancrage_journal where rang = ?", rang)).hasMessageContaining("ajout seulement");
        assertThatThrownBy(() -> jdbc.execute("truncate ancrage_journal")).hasMessageContaining("ajout seulement");
    }

    private JsonNode exporterAncre(Entree premiere) throws Exception {
        consigner();
        ancrer.ancrer().orElseThrow();
        consigner();
        HttpResponse<String> r = interne("/interne/v1/journal?depuis=" + premiere.rang() + "&limite=10");
        assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
        return json.readTree(r.body());
    }

    @Test
    void l_export_signe_se_verifie_hors_ligne_sans_vinasign() throws Exception {
        Entree premiere = consigner();
        JsonNode export = exporterAncre(premiere);
        assertThat(export.get("format").asString()).isEqualTo("vinasign-journal-confiance/2");
        String precedente = premiere.precedente().hex();
        for (JsonNode e : export.get("entrees")) {
            assertThat(e.get("precedente").asString()).isEqualTo(precedente);
            assertThat(VerificateurIndependant.empreinteEntree(e)).isEqualTo(e.get("empreinte").asString());
            precedente = e.get("empreinte").asString();
        }
        assertThat(export.get("ancrages")).isNotEmpty();
        for (JsonNode a : export.get("ancrages")) {
            JsonNode entree = export.get("entrees").get((int) (a.get("rang").asLong() - premiere.rang()));
            assertThat(a.get("tete").asString()).isEqualTo(entree.get("empreinte").asString());
            assertThat(VerificateurIndependant.verifierJeton(a.get("jeton").asString(), a.get("tete").asString(), export.get("certificatsTsa"),
                    CERTIFICATS.ac.certificat())).isEqualTo(Instant.parse(a.get("instant").asString()));
        }
        JsonNode sceau = export.get("sceau");
        String empreinteSceau = VerificateurIndependant.sha256(VerificateurIndependant.formeSceau(export));
        assertThat(sceau.get("empreinte").asString()).isEqualTo(empreinteSceau);
        assertThat(VerificateurIndependant.verifierJeton(sceau.get("jeton").asString(), empreinteSceau, export.get("certificatsTsa"),
                CERTIFICATS.ac.certificat())).isEqualTo(Instant.parse(sceau.get("instant").asString()));
        assertThat(Base64.getDecoder().decode(export.get("certificatsTsa").get(1).asString()))
                .isEqualTo(CERTIFICATS.ac.certificat().getEncoded());
    }

    @Test
    void un_export_signe_depose_est_juge_integre_puis_altere_il_est_juge_rompu() throws Exception {
        Entree premiere = consigner();
        JsonNode export = exporterAncre(premiere);
        HttpResponse<String> r = deposer(export.toString());
        assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
        JsonNode verdict = json.readTree(r.body());
        assertThat(verdict.get("verdict").asString()).isEqualTo("integre");
        assertThat(verdict.get("scelle").asBoolean()).isTrue();
        assertThat(verdict.get("sceau").get("valide").asBoolean()).isTrue();
        assertThat(verdict.get("ancrages").get(0).get("valide").asBoolean()).isTrue();
        assertThat(verdict.get("premierRang").asLong()).isEqualTo(premiere.rang());

        String objet = export.get("entrees").get(1).get("objet").asString();
        JsonNode rompu = json.readTree(deposer(export.toString().replace(objet, "certificat:ff")).body());
        assertThat(rompu.get("verdict").asString()).isEqualTo("rupture");
        assertThat(rompu.get("rupture").asLong()).isEqualTo(premiere.rang() + 1);
    }

    @Test
    void un_jeton_d_une_autre_tete_est_un_jeton_invalide() throws Exception {
        JsonNode export = exporterAncre(consigner());
        JsonNode sceau = export.get("sceau");
        String jetonSceau = sceau.get("jeton").asString();
        String jetonAncrage = export.get("ancrages").get(0).get("jeton").asString();
        JsonNode verdict = json.readTree(deposer(export.toString().replace(jetonAncrage, jetonSceau)).body());
        assertThat(verdict.get("verdict").asString()).isEqualTo("jeton-invalide");
        assertThat(verdict.get("ancrages").get(0).get("motif").asString()).isEqualTo("empreinte-differente");
    }

    @Test
    void un_depot_illisible_ou_trop_volumineux_est_refuse_avec_un_code_stable_sans_recopier_le_contenu() throws Exception {
        HttpResponse<String> illisible = deposer("{\"format\":\"autre\",\"note\":\"jean.dupont@clinique.ca\"}");
        assertThat(illisible.statusCode()).isEqualTo(400);
        assertThat(json.readTree(illisible.body()).get("code").asString()).isEqualTo("export-illisible");
        assertThat(illisible.body()).doesNotContain("dupont");
        HttpResponse<String> trop = deposer(" ".repeat(8 * 1024 * 1024 + 1));
        assertThat(trop.statusCode()).isEqualTo(413);
        assertThat(json.readTree(trop.body()).get("code").asString()).isEqualTo("export-trop-volumineux");
    }

    @Test
    void la_verification_d_un_export_est_refusee_a_un_client_non_autorise() throws Exception {
        HttpResponse<String> r = CERTIFICATS.client(CERTIFICATS.nonAutorise).send(HttpRequest.newBuilder(
                        URI.create("https://localhost:" + portInterne + VERIFICATION)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).isEqualTo(403);
    }
}
