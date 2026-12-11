package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.CertificatsDesAc;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.InventaireAutorites;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatAc;

class PublicationProprietesTest {

    private static final AcEnLigne SIGNATURES = new AcEnLigne("cle", Path.of("signatures.pem"), "SHA-256", null);

    @TempDir
    Path dossier;

    @Test
    void sans_adresse_aucun_point_de_publication() {
        var p = new PublicationProprietes(null, null, null, null);
        assertThat(p.points()).isEmpty();
        assertThat(p.politiques()).isEmpty();
        assertThat(p.fichiersCertificats(Map.of())).isEmpty();
    }

    @Test
    void l_adresse_publique_donne_les_points_de_publication() {
        var p = new PublicationProprietes(URI.create("http://pki.exemple.ca"), Map.of(), Map.of("pc", Path.of("pc.pdf")), Map.of("racine", "Hors ligne (coffre)"));
        assertThat(p.points().orElseThrow().crl("signatures")).hasToString("http://pki.exemple.ca/crl/signatures.crl");
        assertThat(p.politiques()).containsEntry("pc", Path.of("pc.pdf"));
        assertThatThrownBy(() -> new PublicationProprietes(URI.create("https://pki.exemple.ca"), null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void les_certificats_publies_reunissent_les_ac_en_ligne_et_la_racine_sans_doublon() {
        var p = new PublicationProprietes(null, Map.of("racine", Path.of("racine.pem")), null, null);
        assertThat(p.fichiersCertificats(Map.of("signatures", SIGNATURES)))
                .containsOnly(Map.entry("signatures", Path.of("signatures.pem")), Map.entry("racine", Path.of("racine.pem")));
        var doublon = new PublicationProprietes(null, Map.of("signatures", Path.of("autre.pem")), null, null);
        assertThatThrownBy(() -> doublon.fichiersCertificats(Map.of("signatures", SIGNATURES)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("« signatures »");
    }

    @Test
    void un_fichier_de_certificat_vide_empeche_le_demarrage() throws Exception {
        Path vide = Files.writeString(dossier.resolve("vide.pem"), "");
        assertThatThrownBy(() -> new CertificatsAcConfigures(Map.of("racine", vide))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("« racine »");
        Path racine = ServiceEssai.CERTIFICATS.fichier("ac.pem");
        assertThat(new CertificatsAcConfigures(Map.of("racine", racine)).publies()).singleElement()
                .satisfies(ac -> assertThat(ac.sujet()).contains("CN="));
    }

    @Test
    void seul_un_pdf_est_publie_comme_politique_et_le_document_rendu_est_une_copie() throws Exception {
        Path pdf = Files.writeString(dossier.resolve("pc.pdf"), "%PDF-1.7 corps");
        Path court = Files.writeString(dossier.resolve("court.pdf"), "%PD");
        Path texte = Files.writeString(dossier.resolve("cle.pem"), "-----BEGIN PRIVATE KEY-----");
        var politiques = new PolitiquesSurDisque(Map.of("pc", pdf));
        politiques.document("pc").orElseThrow()[0] = 'x';
        assertThat(politiques.document("pc").orElseThrow()).startsWith((byte) '%');
        assertThat(politiques.document("dpc")).isEmpty();
        assertThatThrownBy(() -> new PolitiquesSurDisque(Map.of("pc", court))).hasMessageContaining("n'est pas un PDF");
        Path enTeteSeul = Files.writeString(dossier.resolve("limite.pdf"), "%PDF-");
        assertThat(new PolitiquesSurDisque(Map.of("pc", enTeteSeul)).document("pc")).as("l'en-tête seul suffit").isPresent();
        assertThatThrownBy(() -> new PolitiquesSurDisque(Map.of("pc", texte))).hasMessageContaining("n'est pas un PDF");
        assertThatThrownBy(() -> new PolitiquesSurDisque(Map.of("PC", pdf))).isInstanceOf(IllegalArgumentException.class);
    }

    private static String sha256(String contenu) throws Exception {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(contenu.getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
    }

    @Test
    void sans_manifeste_une_politique_est_inventoriee_sans_version_ni_date() throws Exception {
        Path pdf = Files.writeString(dossier.resolve("pc.pdf"), "%PDF-1.7 corps");
        assertThat(new PolitiquesSurDisque(Map.of("pc", pdf)).inventaire()).singleElement().satisfies(p -> {
            assertThat(p.code()).isEqualTo("pc");
            assertThat(p.version()).isEmpty();
            assertThat(p.date()).isEmpty();
            assertThat(p.empreinteSha256()).isEqualTo(sha256("%PDF-1.7 corps"));
            assertThat(p.taille()).isEqualTo(14);
        });
    }

    @Test
    void le_manifeste_de_publication_donne_version_et_date_quand_son_empreinte_est_celle_du_pdf() throws Exception {
        Path pc = Files.writeString(dossier.resolve("pc.pdf"), "%PDF-1.7 pc");
        Path ph = Files.writeString(dossier.resolve("ph.pdf"), "%PDF-1.7 ph");
        Files.writeString(dossier.resolve("politiques.sha256"), sha256("%PDF-1.7 pc") + "  pc.pdf  version 1.0  date 2027-05-28\n\n"
                + sha256("%PDF-1.7 ph") + " *ph.pdf version 0.1\n");
        var inventaire = new PolitiquesSurDisque(Map.of("pc", pc, "ph", ph)).inventaire();
        assertThat(inventaire).filteredOn(p -> p.code().equals("pc")).singleElement().satisfies(p -> {
            assertThat(p.version()).hasValue("1.0");
            assertThat(p.date()).hasValue(java.time.LocalDate.of(2027, 5, 28));
        });
        assertThat(inventaire).filteredOn(p -> p.code().equals("ph")).singleElement().satisfies(p -> {
            assertThat(p.version()).as("manifeste antérieur, sans date").hasValue("0.1");
            assertThat(p.date()).isEmpty();
        });
    }

    @Test
    void un_manifeste_qui_ne_correspond_pas_au_pdf_ou_illisible_empeche_le_demarrage() throws Exception {
        Path pc = Files.writeString(dossier.resolve("pc.pdf"), "%PDF-1.7 remplace");
        Files.writeString(dossier.resolve("politiques.sha256"), sha256("%PDF-1.7 ancien") + "  pc.pdf  version 1.0\n");
        assertThatThrownBy(() -> new PolitiquesSurDisque(Map.of("pc", pc))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("« pc.pdf »");
        Files.writeString(dossier.resolve("politiques.sha256"), "n'importe quoi\n");
        assertThatThrownBy(() -> new PolitiquesSurDisque(Map.of("pc", pc))).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("illisible");
        Files.writeString(dossier.resolve("politiques.sha256"), sha256("%PDF-1.7 autre") + "  autre.pdf  version 2.0\n");
        assertThat(new PolitiquesSurDisque(Map.of("pc", pc)).inventaire().get(0).version()).as("autre fichier : rien pour pc").isEmpty();
    }

    @Test
    void l_inventaire_donne_l_emplacement_de_la_cle_d_une_ac_en_ligne_ou_celui_declare_a_la_publication_hors_ligne_d_abord() {
        Instant fin = Instant.parse("2035-01-01T00:00:00Z");
        CertificatsDesAc certificats = () -> List.of(new CertificatAc("signatures", new byte[] {1}, "CN=Signatures", fin),
                new CertificatAc("racine", new byte[] {2}, "CN=Racine", fin), new CertificatAc("archives", new byte[] {3}, "CN=Archives", fin));
        var enLigne = Map.of("signatures", new AcEnLigne("cle", Path.of("signatures.pem"), "SHA-256", "HSM site A, partition 2"));
        var publication = new PublicationProprietes(null, null, null, Map.of("racine", "Hors ligne (coffre)"));

        assertThat(new InventaireConfigure(certificats, enLigne, publication).autorites()).containsExactly(
                new InventaireAutorites.Autorite("archives", "CN=Archives", PublicationProprietes.HORS_LIGNE, fin, false),
                new InventaireAutorites.Autorite("racine", "CN=Racine", "Hors ligne (coffre)", fin, false),
                new InventaireAutorites.Autorite("signatures", "CN=Signatures", "HSM site A, partition 2", fin, true));
    }

    @Test
    void l_emplacement_d_une_cle_est_un_libelle_de_configuration_avec_un_defaut_explicite() {
        var p = new PublicationProprietes(null, null, null, Map.of("racine", "Hors ligne (coffre)"));
        assertThat(p.emplacement("racine")).isEqualTo("Hors ligne (coffre)");
        assertThat(p.emplacement("autre")).isEqualTo(PublicationProprietes.HORS_LIGNE);
        assertThat(new AcEnLigne("cle", Path.of("x.pem"), "SHA-256", " ").emplacementCle()).isEqualTo(AcEnLigne.EMPLACEMENT_NON_DECLARE);
        assertThat(new AcEnLigne("cle", Path.of("x.pem"), "SHA-256", "HSM site A, partition 2").emplacementCle())
                .isEqualTo("HSM site A, partition 2");
    }
}
