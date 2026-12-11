package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ExporterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.AncrageRecu;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ExportRecu;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.web.LectureExport.ExportIllisible;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** VS-155 : un export déposé est lu champ par champ, borné, et refusé sans jamais recopier ce qu'il contient. */
class LectureExportTest {

    static final Entree E1 = Entree.suivante(null, Instant.parse("2027-03-10T10:00:00.123456Z"), new CodeOperation("crl-publiee"),
            new Reference("systeme"), new Reference("autorite:signatures"), new Details(Map.of("numero", "12", "profil", "crl")));
    static final Entree E2 = Entree.suivante(E1, Instant.parse("2027-03-10T10:00:01Z"), new CodeOperation("certificat-emis"),
            new Reference("client:plateforme"), new Reference("certificat:0a"), Details.AUCUN);

    private final LectureExport lecture = new LectureExport(2);

    static String entree(Entree e) {
        String details = e.details().attributs().entrySet().stream().map(d -> "\"" + d.getKey() + "\":\"" + d.getValue() + "\"")
                .reduce((a, b) -> a + "," + b).orElse("");
        return "{\"rang\":" + e.rang() + ",\"instant\":\"" + e.instant() + "\",\"operation\":\"" + e.operation().valeur()
                + "\",\"acteur\":\"" + e.acteur().valeur() + "\",\"objet\":\"" + e.objet().valeur() + "\",\"details\":{" + details
                + "},\"precedente\":\"" + e.precedente().hex() + "\",\"empreinte\":\"" + e.empreinte().hex() + "\"}";
    }

    static String v2(String entrees, String ancrages, String sceau) {
        return "{\"format\":\"" + ExporterJournal.FORMAT + "\",\"entrees\":[" + entrees + "],\"ancrages\":[" + ancrages + "]"
                + (sceau == null ? "" : ",\"sceau\":" + sceau) + "}";
    }

    private ExportRecu lire(String json) {
        return lecture.lire(json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void un_export_signe_est_relu_a_l_identique() {
        String jeton = Base64.getEncoder().encodeToString(new byte[] {1, 2});
        ExportRecu lu = lire(v2(entree(E1) + "," + entree(E2), "{\"rang\":1,\"tete\":\"" + E1.empreinte().hex() + "\",\"jeton\":\"" + jeton + "\"}",
                "{\"jeton\":\"" + Base64.getEncoder().encodeToString(new byte[] {3}) + "\"}"));
        assertThat(lu.format()).isEqualTo(ExporterJournal.FORMAT);
        assertThat(lu.entrees()).containsExactly(E1, E2);
        assertThat(lu.ancrages()).containsExactly(new AncrageRecu(1, E1.empreinte(), new byte[] {1, 2}));
        assertThat(lu.sceau().orElseThrow().jeton()).containsExactly(3);
    }

    @Test
    void un_export_du_format_1_n_a_ni_ancrage_ni_sceau() {
        ExportRecu lu = lire("{\"format\":\"vinasign-journal-confiance/1\",\"entrees\":[" + entree(E1) + "],\"ancrages\":\"ignoré\"}");
        assertThat(lu.entrees()).containsExactly(E1);
        assertThat(lu.ancrages()).isEmpty();
        assertThat(lu.sceau()).isEmpty();
    }

    @Test
    void tout_ecart_au_format_est_refuse_sans_recopier_le_contenu() {
        String secret = "jean.dupont@clinique.ca";
        String bonJeton = "\"" + Base64.getEncoder().encodeToString(new byte[] {1}) + "\"";
        String sceau = "{\"jeton\":" + bonJeton + "}";
        List<String> illisibles = List.of(
                "pas du json " + secret,
                "[]",
                "{\"format\":\"vinasign-journal-confiance/9\",\"entrees\":[]}",
                "{\"format\":5}",
                v2(entree(E1).replace("\"acteur\":\"systeme\"", "\"acteur\":\"personnel:" + secret + "\""), "", sceau),
                v2(entree(E1), "", null),
                v2(entree(E1), "", "\"sceau\""),
                v2(entree(E1), "", "{\"jeton\":\"%%%\"}"),
                v2(entree(E1).replace("\"rang\":1", "\"rang\":\"1\""), "", sceau),
                v2(entree(E1).replace("\"rang\":1", "\"rang\":1.5"), "", sceau),
                v2(entree(E1).replace("\"rang\":1", "\"rang\":1.0"), "", sceau),
                v2(entree(E1).replace("\"rang\":1,", ""), "", sceau),
                v2(entree(E1).replace("\"rang\":1", "\"rang\":123456789012345678901234567890"), "", sceau),
                v2(entree(E1).replace("2027-03-10T10:00:00.123456Z", "hier"), "", sceau),
                v2(entree(E1).replace("\"details\":{\"numero\":\"12\",\"profil\":\"crl\"}", "\"details\":[]"), "", sceau),
                v2(entree(E1).replace("\"numero\":\"12\"", "\"numero\":12"), "", sceau),
                v2(entree(E1) + "," + entree(E2) + "," + entree(E2), "", sceau),
                v2(entree(E1), "{},{},{}", sceau),
                v2(entree(E1), "{\"rang\":1,\"tete\":\"zz\",\"jeton\":" + bonJeton + "}", sceau),
                "{\"format\":\"" + ExporterJournal.FORMAT + "\",\"entrees\":{},\"ancrages\":[]," + "\"sceau\":" + sceau + "}",
                "{\"format\":\"" + ExporterJournal.FORMAT + "\",\"ancrages\":[],\"sceau\":" + sceau + "}");
        for (String json : illisibles) {
            assertThatThrownBy(() -> lire(json)).as(json).isInstanceOf(ExportIllisible.class)
                    .hasMessage("Export du journal illisible : format, champ ou valeur invalide.")
                    .hasMessageNotContaining("dupont");
        }
    }

    @Test
    void la_borne_s_applique_aux_entrees_et_aux_ancrages_un_export_a_la_borne_passe() {
        assertThat(lire(v2(entree(E1) + "," + entree(E2), "", "{\"jeton\":\"AQ==\"}")).entrees()).hasSize(2);
    }
}
