package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * VS-155, console : la recherche dans le journal sur PostgreSQL. La base est partagée entre les essais : chaque
 * vérification se borne par un curseur posé juste après ce que l'essai vient de consigner.
 */
class JournalConsoleIntegreTest extends ServiceEssai {

    private static final String ENTREES = "/interne/v1/journal/entrees";
    private static final String OPERATION = "certificat-emis";

    @Autowired
    ConsignerOperation consigner;

    private final ObjectMapper json = new ObjectMapper();

    private List<Long> consignerTrois() {
        List<Long> rangs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Entree e = consigner.consigner(new CodeOperation(OPERATION), new Reference("client:console"), new Reference("certificat:c" + i),
                    new Details(Map.of("profil", "cachet")));
            rangs.add(e.rang());
        }
        return rangs;
    }

    private JsonNode lire(String requete) throws Exception {
        HttpResponse<String> r = interne(ENTREES + requete);
        assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
        return json.readTree(r.body());
    }

    private static List<Long> rangs(JsonNode page) {
        List<Long> rangs = new ArrayList<>();
        page.get("entrees").forEach(e -> rangs.add(e.get("rang").asLong()));
        return rangs;
    }

    @Test
    void les_entrees_viennent_des_plus_recentes_par_pages_chainees_par_le_curseur() throws Exception {
        List<Long> nos = consignerTrois();
        long apres = nos.get(2) + 1;
        JsonNode premiere = lire("?operation=" + OPERATION + "&avant=" + apres + "&limite=2");
        assertThat(rangs(premiere)).containsExactly(nos.get(2), nos.get(1));
        assertThat(premiere.get("suivant").asLong()).isEqualTo(nos.get(1));
        JsonNode e = premiere.get("entrees").get(0);
        assertThat(e.get("operation").asString()).isEqualTo(OPERATION);
        assertThat(e.get("acteur").asString()).isEqualTo("client:console");
        assertThat(e.get("details").get("profil").asString()).isEqualTo("cachet");
        assertThat(e.get("empreinte").asString()).hasSize(64);

        JsonNode suite = lire("?operation=" + OPERATION + "&avant=" + premiere.get("suivant").asLong() + "&limite=1");
        assertThat(rangs(suite)).containsExactly(nos.get(0));
    }

    @Test
    void la_periode_est_en_jours_utc_et_le_dernier_jour_est_inclus() throws Exception {
        List<Long> nos = consignerTrois();
        LocalDate aujourdhui = LocalDate.now(ZoneOffset.UTC);
        String borne = "&avant=" + (nos.get(2) + 1) + "&limite=3";
        assertThat(rangs(lire("?du=" + aujourdhui + "&au=" + aujourdhui + borne))).containsExactlyElementsOf(nos.reversed());
        JsonNode hier = lire("?au=" + aujourdhui.minusDays(1) + borne);
        assertThat(rangs(hier)).doesNotContainAnyElementsOf(nos);
        assertThat(rangs(lire("?du=" + aujourdhui.plusDays(1) + borne))).isEmpty();
        assertThat(lire("?du=" + aujourdhui.plusDays(1)).get("suivant").isNull()).isTrue();
    }

    @Test
    void sans_filtre_la_page_compte_cinquante_entrees_au_plus() throws Exception {
        assertThat(lire("").get("entrees").size()).isBetween(1, 50);
    }

    @Test
    void un_filtre_invalide_est_refuse_avec_un_code_stable_sans_detail_interne() throws Exception {
        for (String requete : List.of("?limite=0", "?limite=201", "?limite=dix", "?avant=0", "?avant=x", "?du=2026-13-01",
                "?du=2026-12-06&au=2026-12-05", "?operation=" + "%20")) {
            HttpResponse<String> r = interne(ENTREES + requete);
            assertThat(r.statusCode()).as(requete).isEqualTo(400);
            JsonNode corps = json.readTree(r.body());
            assertThat(corps.get("code").asString()).isEqualTo("parametres-invalides");
            assertThat(corps.get("erreur").asString()).doesNotContain("journal_operation").doesNotContain("Exception");
        }
        HttpResponse<String> malType = interne("/interne/v1/journal?depuis=abc");
        assertThat(malType.statusCode()).isEqualTo(400);
        JsonNode corps = json.readTree(malType.body());
        assertThat(corps.get("code").asString()).isEqualTo("parametres-invalides");
        assertThat(corps.get("erreur").asString()).contains("depuis").doesNotContain("NumberFormat");
    }

    @Test
    void la_verification_annonce_l_absence_d_ancrage_par_une_valeur_nulle() throws Exception {
        JsonNode verification = json.readTree(interne("/interne/v1/journal/verification").body());
        assertThat(verification.has("dernierAncrage")).isTrue();
        assertThat(verification.get("dernierAncrage").isNull()).isTrue();
        assertThat(verification.get("integre").asBoolean()).isTrue();
    }
}
