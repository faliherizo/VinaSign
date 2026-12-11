package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations.OperationInconnue;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations.RangDejaPris;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * VS-155 sur PostgreSQL : ajout seulement (déclencheur), rangs et liens uniques, codes du référentiel, export vérifiable
 * sans VinaSign. Les essais partagent la base : ils raisonnent sur ce qu'ils ajoutent, jamais sur un nombre absolu.
 */
class JournalIntegreTest extends ServiceEssai {

    @Autowired
    ConsignerOperation consigner;

    @Autowired
    JournalOperations journal;

    @Autowired
    JdbcTemplate jdbc;

    private final ObjectMapper json = new ObjectMapper();

    private Entree consigner(String operation) {
        return consigner.consigner(new CodeOperation(operation), new Reference("client:plateforme"),
                new Reference("certificat:" + UUID.randomUUID().toString().substring(0, 8)), new Details(Map.of("profil", "cachet")));
    }

    @Test
    void le_demarrage_du_service_est_consigne() {
        assertThat(jdbc.queryForObject("select count(*) from journal_operation where operation = 'service-demarre'", Integer.class))
                .isPositive();
    }

    @Test
    void une_entree_relue_est_identique_a_celle_consignee() {
        Entree e = consigner("certificat-emis");
        assertThat(journal.lire(e.rang(), 1)).containsExactly(e);
        assertThat(journal.derniere()).isPresent();
    }

    @Test
    void la_base_refuse_toute_modification_suppression_ou_vidange() {
        long rang = consigner("certificat-emis").rang();
        assertThatThrownBy(() -> jdbc.update("update journal_operation set acteur = 'systeme' where rang = ?", rang))
                .isInstanceOf(UncategorizedSQLException.class).hasMessageContaining("ajout seulement");
        assertThatThrownBy(() -> jdbc.update("delete from journal_operation where rang = ?", rang))
                .hasMessageContaining("ajout seulement");
        // VS-155 : ancrage_journal référence le journal ; PostgreSQL refuse alors la vidange sur la clé étrangère avant
        // même le déclencheur. L'un ou l'autre suffit, l'entrée doit survivre.
        assertThatThrownBy(() -> jdbc.execute("truncate journal_operation"))
                .satisfies(e -> assertThat(e.getMessage()).containsAnyOf("ajout seulement", "ancrage_journal"));
        assertThat(jdbc.queryForObject("select count(*) from journal_operation where rang = ?", Long.class, rang)).isEqualTo(1L);
    }

    @Test
    void un_rang_deja_pris_est_signale_au_cas_d_utilisation() {
        Entree tete = consigner("certificat-emis");
        Entree doublon = Entree.suivante(journal.lire(tete.rang() - 1, 1).get(0), Instant.now(), new CodeOperation("certificat-emis"),
                new Reference("systeme"), new Reference("certificat:ff"), Details.AUCUN);
        assertThatThrownBy(() -> journal.ajouter(doublon)).isInstanceOf(RangDejaPris.class);
    }

    @Test
    void un_code_absent_du_referentiel_est_refuse_et_un_code_ajoute_en_base_est_accepte_sans_redeploiement() {
        assertThatThrownBy(() -> consigner("operation-inconnue")).isInstanceOf(OperationInconnue.class);
        jdbc.update("insert into type_operation_confiance (code, libelle_fr, libelle_en, ordre) values (?, ?, ?, ?) "
                + "on conflict do nothing", "essai-ajoute-en-base", "Essai", "Test", 999);
        assertThat(consigner("essai-ajoute-en-base").operation().valeur()).isEqualTo("essai-ajoute-en-base");
    }

    @Test
    void le_journal_entier_est_verifie_integre_par_la_route_interne() throws Exception {
        consigner("crl-publiee");
        JsonNode verification = json.readTree(interne("/interne/v1/journal/verification").body());
        assertThat(verification.get("integre").asBoolean()).isTrue();
        assertThat(verification.get("rupture").isNull()).isTrue();
        assertThat(verification.get("tete").asString()).isEqualTo(journal.derniere().orElseThrow().empreinte().hex());
    }

    @Test
    void l_export_se_verifie_sans_vinasign_par_sa_forme_canonique() throws Exception {
        Entree premiere = consigner("revocation-confirmee");
        consigner("certificat-emis");
        JsonNode export = json.readTree(interne("/interne/v1/journal?depuis=" + premiere.rang() + "&limite=2").body());
        assertThat(export.get("format").asString()).isEqualTo("vinasign-journal-confiance/2");
        assertThat(export.get("algorithme").asString()).isEqualTo("SHA-256");
        assertThat(export.get("verification").get("integre").asBoolean()).isTrue();
        String precedente = premiere.precedente().hex();
        for (JsonNode e : export.get("entrees")) {
            assertThat(e.get("precedente").asString()).isEqualTo(precedente);
            assertThat(recalculer(e)).isEqualTo(e.get("empreinte").asString());
            precedente = e.get("empreinte").asString();
        }
        assertThat(export.get("entrees")).hasSize(2);
    }

    /** Ce que ferait un auditeur, avec la seule description de l'export : rien de VinaSign n'est appelé ici. */
    private static String recalculer(JsonNode e) throws Exception {
        long micro = ChronoUnit.MICROS.between(Instant.EPOCH, Instant.parse(e.get("instant").asString()));
        String details = e.get("details").propertyStream()
                .sorted(Map.Entry.comparingByKey()).map(d -> d.getKey() + "=" + d.getValue().asString()).collect(Collectors.joining(";"));
        String canonique = String.join("|", e.get("rang").asString(), Long.toString(micro), e.get("operation").asString(),
                e.get("acteur").asString(), e.get("objet").asString(), details, e.get("precedente").asString());
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonique.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void des_parametres_d_export_invalides_rendent_400() throws Exception {
        assertThat(interne("/interne/v1/journal?depuis=0").statusCode()).isEqualTo(400);
        assertThat(interne("/interne/v1/journal?limite=100000").statusCode()).isEqualTo(400);
    }

    @Test
    void le_journal_n_est_pas_expose_sur_le_connecteur_public_ni_a_un_client_non_autorise() throws Exception {
        assertThat(interne(CERTIFICATS.client(CERTIFICATS.nonAutorise), "/interne/v1/journal").statusCode()).isEqualTo(403);
    }

    @Test
    void l_origine_publiee_est_celle_du_domaine() throws Exception {
        assertThat(json.readTree(interne("/interne/v1/journal?limite=1").body()).get("origine").asString())
                .isEqualTo(Empreinte.ORIGINE.hex());
    }
}
