package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.AncrerJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsulterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ExporterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.VerifierExport;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.HorodatageJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Ancrage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ControleJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.JetonHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.MotifJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.RechercheJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.SceauExport;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerificationChaine;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.JournalProprietes;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * Formes publiées par la route interne du journal : export signé, intégrité avec dernier ancrage, verdict sur un export
 * déposé, refus avec leur code stable. Les cas d'usage tournent sur des doubles ; PostgreSQL et VinaSign Time réels sont
 * éprouvés par AncrageIntegreTest.
 */
class JournalControleurTest {

    private static final Instant T = Instant.parse("2027-03-10T10:00:00Z");

    private final List<Entree> journal = new ArrayList<>();
    private final List<Ancrage> ancres = new ArrayList<>();
    private boolean tsaEnPanne;

    private final JournalOperations operations = new JournalOperations() {
        @Override
        public Optional<Entree> derniere() {
            return journal.isEmpty() ? Optional.empty() : Optional.of(journal.get(journal.size() - 1));
        }

        @Override
        public void ajouter(Entree entree) {
            journal.add(entree);
        }

        @Override
        public List<Entree> lire(long depuis, int limite) {
            return journal.stream().filter(e -> e.rang() >= depuis).limit(limite).toList();
        }

        @Override
        public List<Entree> rechercher(RechercheJournal recherche, int nombre) {
            return journal.reversed().stream().limit(nombre).toList();
        }
    };

    private final AncragesJournal ancrages = new AncragesJournal() {
        @Override
        public Optional<Ancrage> dernier() {
            return ancres.isEmpty() ? Optional.empty() : Optional.of(ancres.get(ancres.size() - 1));
        }

        @Override
        public void ajouter(Ancrage ancrage) {
            ancres.add(ancrage);
        }

        @Override
        public List<Ancrage> entre(long premier, long dernier) {
            return ancres.stream().filter(a -> a.rang() >= premier && a.rang() <= dernier).toList();
        }
    };

    /** « Jeton » d'essai : l'empreinte attestée en ASCII ; le vérificateur l'accepte si elle est celle attendue. */
    private final HorodatageJournal tsa = new HorodatageJournal() {
        @Override
        public JetonHorodatage horodater(Empreinte empreinte) {
            if (tsaEnPanne) {
                throw new HorodatageIndisponible("essai", null);
            }
            return new JetonHorodatage(empreinte.hex().getBytes(StandardCharsets.US_ASCII), T);
        }

        @Override
        public List<byte[]> certificats() {
            return List.of(new byte[] {1, 2, 3});
        }
    };

    private final ConsignerOperation consigner = new ConsignerOperation(operations, Clock.fixed(T, ZoneOffset.UTC));
    private final AncrerJournal ancrer = new AncrerJournal(operations, ancrages, tsa, consigner);
    private final ConsulterJournal consulter = new ConsulterJournal(operations, 10);
    private final JournalControleur controleur = new JournalControleur(new JournalControleur.Usages(consulter,
            new ExporterJournal(consulter, ancrages, tsa),
            new VerifierExport((jeton, attendue) -> new String(jeton, StandardCharsets.US_ASCII).equals(attendue.hex())
                    ? new ControleJeton.Valide(T) : new ControleJeton.Invalide(MotifJeton.SIGNATURE_INVALIDE)), ancrer),
            new JournalProprietes(10, 4096, new JournalProprietes.Ancrage(Duration.ofHours(1), Duration.ofMinutes(5))));

    private Entree consigner(String objet) {
        return consigner.consigner(new CodeOperation("certificat-emis"), new Reference("systeme"), new Reference("certificat:" + objet),
                new Details(Map.of("profil", "cachet")));
    }

    private static MockHttpServletRequest depot(byte[] corps) {
        MockHttpServletRequest requete = new MockHttpServletRequest("POST", "/interne/v1/journal/export/verification");
        requete.setContent(corps);
        return requete;
    }

    @Test
    void une_chaine_rompue_est_publiee_avec_le_rang_fautif() {
        Empreinte tete = Empreinte.calculer("tete");
        var publiee = JournalControleur.Verification.de(new VerificationChaine(false, 7, OptionalLong.of(5), tete, 5));
        assertThat(publiee).isEqualTo(new JournalControleur.Verification(false, 7, 5L, tete.hex()));
    }

    @Test
    void l_integrite_publie_le_dernier_ancrage_une_fois_fait() {
        consigner("0a");
        assertThat(controleur.verifier().dernierAncrage()).isNull();
        ancrer.ancrer();
        JournalControleur.Integrite integrite = controleur.verifier();
        assertThat(integrite.dernierAncrage()).isEqualTo(T);
        assertThat(integrite.integre()).isTrue();
        assertThat(integrite.entrees()).isEqualTo(2);
        assertThat(integrite.tete()).isEqualTo(journal.get(1).empreinte().hex());
        assertThat(integrite.rupture()).isNull();
    }

    @Test
    void l_export_signe_decrit_tout_ce_qu_il_faut_pour_le_verifier_hors_ligne() {
        Entree e = consigner("0a");
        Ancrage a = ancrer.ancrer().orElseThrow();
        JournalControleur.Export export = controleur.exporter(1, 10);
        assertThat(export.format()).isEqualTo("vinasign-journal-confiance/2");
        assertThat(export.algorithme()).isEqualTo("SHA-256");
        assertThat(export.formeCanonique()).isEqualTo(JournalControleur.FORME_CANONIQUE);
        assertThat(export.origine()).isEqualTo(Empreinte.ORIGINE.hex());
        assertThat(export.ancrage()).contains("messageImprint");
        assertThat(export.entrees()).hasSize(2);
        assertThat(export.entrees().get(0)).isEqualTo(new JournalControleur.EntreeExportee(e.rang(), e.instant().toString(),
                "certificat-emis", "systeme", "certificat:0a", Map.of("profil", "cachet"), e.precedente().hex(), e.empreinte().hex()));
        assertThat(export.verification().integre()).isTrue();
        assertThat(export.ancrages()).containsExactly(new JournalControleur.AncrageExporte(a.rang(), a.tete().hex(), T.toString(),
                Base64.getEncoder().encodeToString(a.jeton().der())));
        assertThat(export.certificatsTsa()).containsExactly(Base64.getEncoder().encodeToString(new byte[] {1, 2, 3}));
        Empreinte sceau = SceauExport.empreinte(ExporterJournal.FORMAT, journal, List.of(a));
        assertThat(export.sceau()).isEqualTo(new JournalControleur.SceauExporte(SceauExport.FORME, sceau.hex(), T.toString(),
                Base64.getEncoder().encodeToString(sceau.hex().getBytes(StandardCharsets.US_ASCII))));
    }

    private byte[] exportSigne() {
        JournalControleur.Export export = controleur.exporter(1, 10);
        StringBuilder json = new StringBuilder("{\"format\":\"" + export.format() + "\",\"entrees\":[");
        for (int i = 0; i < journal.size(); i++) {
            json.append(i == 0 ? "" : ",").append(LectureExportTest.entree(journal.get(i)));
        }
        json.append("],\"ancrages\":[");
        for (int i = 0; i < export.ancrages().size(); i++) {
            JournalControleur.AncrageExporte a = export.ancrages().get(i);
            json.append(i == 0 ? "" : ",").append("{\"rang\":").append(a.rang()).append(",\"tete\":\"").append(a.tete())
                    .append("\",\"jeton\":\"").append(a.jeton()).append("\"}");
        }
        return json.append("],\"sceau\":{\"jeton\":\"").append(export.sceau().jeton()).append("\"}}").toString()
                .getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void un_export_signe_depose_est_juge_integre_avec_le_detail_de_chaque_jeton() throws Exception {
        consigner("0a");
        ancrer.ancrer();
        ResponseEntity<?> reponse = controleur.verifierExport(depot(exportSigne()));
        assertThat(reponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        JournalControleur.VerdictRendu v = (JournalControleur.VerdictRendu) reponse.getBody();
        assertThat(v).isEqualTo(new JournalControleur.VerdictRendu(ExporterJournal.FORMAT, "integre", 2, 1L, 2L, null, null, true,
                new JournalControleur.Controle(true, T, null), List.of(new JournalControleur.ControleAncrageRendu(1, true, T, null))));
    }

    @Test
    void un_jeton_d_ancrage_invalide_est_rendu_avec_son_rang_et_son_motif() throws Exception {
        consigner("0a");
        ancrer.ancrer();
        String altere = new String(exportSigne(), StandardCharsets.UTF_8).replaceFirst("\"jeton\":\"[^\"]+\"",
                "\"jeton\":\"" + Base64.getEncoder().encodeToString("faux".getBytes(StandardCharsets.US_ASCII)) + "\"");
        JournalControleur.VerdictRendu v = (JournalControleur.VerdictRendu) controleur.verifierExport(
                depot(altere.getBytes(StandardCharsets.UTF_8))).getBody();
        assertThat(v.verdict()).isEqualTo("jeton-invalide");
        assertThat(v.rangJetonInvalide()).isEqualTo(1L);
        assertThat(v.ancrages()).containsExactly(new JournalControleur.ControleAncrageRendu(1, false, null, "signature-invalide"));
        assertThat(v.sceau()).as("le sceau couvre la tête annoncée, pas le jeton").isEqualTo(new JournalControleur.Controle(true, T, null));
    }

    @Test
    void un_export_vide_du_format_1_est_rendu_sans_borne_ni_sceau() throws Exception {
        JournalControleur.VerdictRendu v = (JournalControleur.VerdictRendu) controleur.verifierExport(
                depot("{\"format\":\"vinasign-journal-confiance/1\",\"entrees\":[]}".getBytes(StandardCharsets.UTF_8))).getBody();
        assertThat(v).isEqualTo(new JournalControleur.VerdictRendu("vinasign-journal-confiance/1", "integre", 0, null, null, null, null,
                false, null, List.of()));
    }

    @Test
    void une_entree_alteree_est_une_rupture_au_rang_fautif() throws Exception {
        consigner("0a");
        consigner("0b");
        String altere = new String(exportSigne(), StandardCharsets.UTF_8).replace("certificat:0b", "certificat:0c");
        JournalControleur.VerdictRendu v = (JournalControleur.VerdictRendu) controleur.verifierExport(
                depot(altere.getBytes(StandardCharsets.UTF_8))).getBody();
        assertThat(v.verdict()).isEqualTo("rupture");
        assertThat(v.rupture()).isEqualTo(2L);
    }

    @Test
    void un_depot_au_dela_de_la_taille_maximale_est_refuse_sans_etre_lu() throws Exception {
        ResponseEntity<?> trop = controleur.verifierExport(depot(new byte[4097]));
        assertThat(trop.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        assertThat(trop.getBody()).isEqualTo(Map.of("code", "export-trop-volumineux", "erreur", "Export trop volumineux : 4096 octets au plus."));
        byte[] juste = new byte[4096];
        java.util.Arrays.fill(juste, (byte) ' ');
        assertThatThrownBy(() -> controleur.verifierExport(depot(juste))).as("à la borne : lu, puis jugé illisible")
                .isInstanceOf(LectureExport.ExportIllisible.class);
    }

    @Test
    void les_refus_portent_un_code_stable_et_un_message_sans_contenu_recu() {
        ResponseEntity<Map<String, String>> illisible = controleur.exportIllisible(
                org.junit.jupiter.api.Assertions.assertThrows(LectureExport.ExportIllisible.class,
                        () -> new LectureExport(1).lire("x".getBytes(StandardCharsets.UTF_8))));
        assertThat(illisible.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(illisible.getBody()).containsEntry("code", "export-illisible");
        tsaEnPanne = true;
        HorodatageJournal.HorodatageIndisponible panne = org.junit.jupiter.api.Assertions.assertThrows(
                HorodatageJournal.HorodatageIndisponible.class, () -> controleur.exporter(1, 10));
        ResponseEntity<Map<String, String>> indisponible = controleur.horodatageIndisponible(panne);
        assertThat(indisponible.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(indisponible.getBody()).isEqualTo(Map.of("code", "horodatage-indisponible",
                "erreur", "VinaSign Time n'a pas pu sceller l'export ; réessayez."));
    }
}
