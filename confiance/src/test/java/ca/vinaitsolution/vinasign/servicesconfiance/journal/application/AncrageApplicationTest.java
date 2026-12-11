package ca.vinaitsolution.vinasign.servicesconfiance.journal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.HorodatageJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.VerificationJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Ancrage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.AncrageRecu;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ControleJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ExportRecu;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.JetonHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.MotifJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.SceauExport;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerdictExport;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** VS-155 : ancrer sans doublon, exporter scellé, vérifier un export sans rien croire de lui. */
class AncrageApplicationTest {

    private static final Instant T = Instant.parse("2027-03-10T10:00:00Z");

    private final JournalEnMemoire journal = new JournalEnMemoire();
    private final ConsignerOperation consigner = new ConsignerOperation(journal, Clock.fixed(T, ZoneOffset.UTC));
    private final AncragesEnMemoire ancrages = new AncragesEnMemoire();
    private final TsaEnMemoire tsa = new TsaEnMemoire();
    private final AncrerJournal ancrer = new AncrerJournal(journal, ancrages, tsa, consigner);

    /** Double des jetons d'ancrage ; le stockage réel est éprouvé sur PostgreSQL (AncrageIntegreTest). */
    static final class AncragesEnMemoire implements AncragesJournal {
        final List<Ancrage> ancrages = new ArrayList<>();
        boolean dejaFait;

        @Override
        public Optional<Ancrage> dernier() {
            return ancrages.isEmpty() ? Optional.empty() : Optional.of(ancrages.get(ancrages.size() - 1));
        }

        @Override
        public void ajouter(Ancrage ancrage) {
            if (dejaFait) {
                throw new AncrageDejaFait(ancrage.rang(), null);
            }
            ancrages.add(ancrage);
        }

        @Override
        public List<Ancrage> entre(long premier, long dernier) {
            return ancrages.stream().filter(a -> a.rang() >= premier && a.rang() <= dernier).toList();
        }
    }

    /** TSA d'essai : le « jeton » est l'empreinte attestée, en octets ; elle compte ses émissions. */
    static final class TsaEnMemoire implements HorodatageJournal, VerificationJeton {
        final List<Empreinte> horodatees = new ArrayList<>();
        final Map<String, ControleJeton> refus = new HashMap<>();

        @Override
        public JetonHorodatage horodater(Empreinte empreinte) {
            horodatees.add(empreinte);
            return new JetonHorodatage(empreinte.hex().getBytes(StandardCharsets.US_ASCII), T);
        }

        @Override
        public List<byte[]> certificats() {
            return List.of(new byte[] {42});
        }

        @Override
        public ControleJeton verifier(byte[] jeton, Empreinte attendue) {
            String atteste = new String(jeton, StandardCharsets.US_ASCII);
            if (refus.containsKey(atteste)) {
                return refus.get(atteste);
            }
            return atteste.equals(attendue.hex()) ? new ControleJeton.Valide(T) : new ControleJeton.Invalide(MotifJeton.EMPREINTE_DIFFERENTE);
        }
    }

    private Entree consigner(String objet) {
        return consigner.consigner(new CodeOperation("certificat-emis"), new Reference("systeme"), new Reference("certificat:" + objet),
                Details.AUCUN);
    }

    @Test
    void la_tete_est_ancree_le_jeton_conserve_et_l_ancrage_consigne() {
        Entree tete = consigner("0a");
        Ancrage a = ancrer.ancrer().orElseThrow();
        assertThat(a.rang()).isEqualTo(tete.rang());
        assertThat(a.tete()).isEqualTo(tete.empreinte());
        assertThat(tsa.horodatees).containsExactly(tete.empreinte());
        assertThat(ancrages.ancrages).containsExactly(a);
        Entree consignation = journal.derniere().orElseThrow();
        assertThat(consignation.operation()).isEqualTo(Ancrage.OPERATION);
        assertThat(consignation.acteur()).isEqualTo(AncrerJournal.SYSTEME);
        assertThat(consignation.objet()).isEqualTo(AncrerJournal.JOURNAL);
        assertThat(consignation.details()).isEqualTo(a.details());
        assertThat(ancrer.dernierAncrage()).hasValue(T);
    }

    @Test
    void sans_mouvement_de_la_tete_rien_n_est_ancre_ni_consigne() {
        assertThat(ancrer.ancrer()).as("journal vide").isEmpty();
        assertThat(ancrer.dernierAncrage()).isEmpty();
        consigner("0a");
        ancrer.ancrer();
        int consignees = journal.entrees.size();
        assertThat(ancrer.ancrer()).isEmpty();
        assertThat(journal.entrees).hasSize(consignees);
        assertThat(tsa.horodatees).hasSize(1);
        consigner("0b");
        assertThat(ancrer.ancrer()).isPresent();
        assertThat(ancrages.ancrages).hasSize(2);
    }

    @Test
    void une_autre_instance_qui_a_deja_ancre_ce_rang_arrete_l_ancrage_sans_consigner() {
        consigner("0a");
        ancrages.dejaFait = true;
        int consignees = journal.entrees.size();
        assertThat(ancrer.ancrer()).isEmpty();
        assertThat(journal.entrees).hasSize(consignees);
    }

    @Test
    void l_export_porte_les_ancrages_de_l_extrait_les_certificats_et_un_sceau_sur_sa_forme_canonique() {
        consigner("0a");
        Ancrage a = ancrer.ancrer().orElseThrow();
        consigner("0b");
        ExporterJournal exporter = new ExporterJournal(new ConsulterJournal(journal, 100), ancrages, tsa);
        ExporterJournal.ExportSigne export = exporter.exporter(1, 100);
        assertThat(export.entrees()).hasSize(3);
        assertThat(export.verification().integre()).isTrue();
        assertThat(export.ancrages()).containsExactly(a);
        assertThat(export.certificats()).hasSize(1);
        Empreinte attendue = SceauExport.empreinte(ExporterJournal.FORMAT, export.entrees(), List.of(a));
        assertThat(export.sceau().empreinte()).isEqualTo(attendue);
        assertThat(tsa.verifier(export.sceau().jeton().der(), attendue).valide()).isTrue();
        assertThat(exporter.exporter(2, 100).ancrages()).as("ancrage hors de l'extrait").isEmpty();
        assertThat(exporter.exporter(1, 1).ancrages()).containsExactly(a);
    }

    @Test
    void un_extrait_vide_est_scelle_sans_ancrage() {
        ExporterJournal.ExportSigne export = new ExporterJournal(new ConsulterJournal(journal, 100), ancrages, tsa).exporter(5, 10);
        assertThat(export.entrees()).isEmpty();
        assertThat(export.ancrages()).isEmpty();
        assertThat(export.sceau().empreinte()).isEqualTo(SceauExport.empreinte(ExporterJournal.FORMAT, List.of(), List.of()));
    }

    @Test
    void l_indisponibilite_de_la_tsa_remonte_au_lieu_d_un_export_non_scelle() {
        HorodatageJournal enPanne = new HorodatageJournal() {
            @Override
            public JetonHorodatage horodater(Empreinte empreinte) {
                throw new HorodatageIndisponible("essai", null);
            }

            @Override
            public List<byte[]> certificats() {
                return List.of();
            }
        };
        assertThatThrownBy(() -> new ExporterJournal(new ConsulterJournal(journal, 10), ancrages, enPanne).exporter(1, 10))
                .isInstanceOf(HorodatageJournal.HorodatageIndisponible.class).hasMessageContaining("essai");
    }

    private ExportRecu exportRecu(List<Entree> entrees, List<AncrageRecu> annonces) {
        Empreinte sceau = SceauExport.empreinte(ExporterJournal.FORMAT, entrees, annonces);
        return new ExportRecu(ExporterJournal.FORMAT, entrees, annonces,
                Optional.of(new ExportRecu.Sceau(sceau.hex().getBytes(StandardCharsets.US_ASCII))));
    }

    private static AncrageRecu annonce(Entree e) {
        return new AncrageRecu(e.rang(), e.empreinte(), e.empreinte().hex().getBytes(StandardCharsets.US_ASCII));
    }

    @Test
    void un_export_dont_chaque_jeton_atteste_ce_qu_il_annonce_est_integre() {
        Entree a = consigner("0a");
        Entree b = consigner("0b");
        VerdictExport v = new VerifierExport(tsa).verifier(exportRecu(List.of(a, b), List.of(annonce(a))));
        assertThat(v.etat()).isEqualTo(VerdictExport.Etat.INTEGRE);
        assertThat(v.ancrages()).hasSize(1);
        assertThat(v.ancrages().get(0).rang()).isEqualTo(a.rang());
        assertThat(v.sceau()).hasValue(new ControleJeton.Valide(T));
        assertThat(v.format()).isEqualTo(ExporterJournal.FORMAT);
        assertThat(v.chaine().entrees()).isEqualTo(2);
    }

    @Test
    void un_ancrage_hors_extrait_ou_dont_la_tete_differe_est_refuse_sans_interroger_la_cryptographie() {
        Entree a = consigner("0a");
        Entree b = consigner("0b");
        tsa.refus.put(a.empreinte().hex(), new ControleJeton.Valide(T));
        AncrageRecu horsExtrait = new AncrageRecu(9, a.empreinte(), a.empreinte().hex().getBytes(StandardCharsets.US_ASCII));
        AncrageRecu teteDifferente = new AncrageRecu(b.rang(), a.empreinte(), a.empreinte().hex().getBytes(StandardCharsets.US_ASCII));
        VerdictExport v = new VerifierExport(tsa).verifier(exportRecu(List.of(a, b), List.of(horsExtrait, teteDifferente)));
        assertThat(v.etat()).isEqualTo(VerdictExport.Etat.JETON_INVALIDE);
        assertThat(v.ancrages().stream().map(c -> ((ControleJeton.Invalide) c.controle()).motif()))
                .containsExactly(MotifJeton.RANG_HORS_EXTRAIT, MotifJeton.EMPREINTE_DIFFERENTE);
    }

    @Test
    void un_jeton_d_ancrage_que_la_cryptographie_refuse_rend_le_verdict_jeton_invalide() {
        Entree a = consigner("0a");
        tsa.refus.put(a.empreinte().hex(), new ControleJeton.Invalide(MotifJeton.CERTIFICAT_HORS_HIERARCHIE));
        VerdictExport v = new VerifierExport(tsa).verifier(exportRecu(List.of(a), List.of(annonce(a))));
        assertThat(v.etat()).isEqualTo(VerdictExport.Etat.JETON_INVALIDE);
        assertThat(v.rangJetonInvalide()).hasValue(a.rang());
    }

    @Test
    void le_sceau_est_verifie_contre_la_forme_canonique_recalculee_et_non_contre_ce_que_l_export_declare() {
        Entree a = consigner("0a");
        Entree b = consigner("0b");
        ExportRecu scelle = exportRecu(List.of(a, b), List.of());
        ExportRecu tronque = new ExportRecu(scelle.format(), List.of(a), List.of(), scelle.sceau());
        VerdictExport v = new VerifierExport(tsa).verifier(tronque);
        assertThat(v.chaine().integre()).as("un extrait tronqué reste une chaîne cohérente").isTrue();
        assertThat(v.etat()).isEqualTo(VerdictExport.Etat.SCEAU_INVALIDE);
    }

    @Test
    void un_export_du_format_1_se_verifie_sans_sceau_et_une_entree_alteree_est_une_rupture() {
        Entree a = consigner("0a");
        Entree b = consigner("0b");
        ExportRecu ancien = new ExportRecu("vinasign-journal-confiance/1", List.of(a, b), List.of(), Optional.empty());
        VerdictExport v = new VerifierExport(tsa).verifier(ancien);
        assertThat(v.etat()).isEqualTo(VerdictExport.Etat.INTEGRE);
        assertThat(v.sceau()).isEmpty();
        Entree alteree = new Entree(b.rang(), b.instant(), b.operation(), new Reference("client:intrus"), b.objet(), b.details(),
                b.precedente(), b.empreinte());
        VerdictExport rompu = new VerifierExport(tsa).verifier(new ExportRecu(ancien.format(), List.of(a, alteree), List.of(), Optional.empty()));
        assertThat(rompu.etat()).isEqualTo(VerdictExport.Etat.RUPTURE);
        assertThat(rompu.chaine().rupture()).hasValue(b.rang());
    }
}
