package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;

class PublicationProprietesTest {

    private static final AcEnLigne SIGNATURES = new AcEnLigne("cle", Path.of("signatures.pem"), "SHA-256");

    @TempDir
    Path dossier;

    @Test
    void sans_adresse_aucun_point_de_publication() {
        var p = new PublicationProprietes(null, null, null);
        assertThat(p.points()).isEmpty();
        assertThat(p.politiques()).isEmpty();
        assertThat(p.fichiersCertificats(Map.of())).isEmpty();
    }

    @Test
    void l_adresse_publique_donne_les_points_de_publication() {
        var p = new PublicationProprietes(URI.create("http://pki.exemple.ca"), Map.of(), Map.of("pc", Path.of("pc.pdf")));
        assertThat(p.points().orElseThrow().crl("signatures")).hasToString("http://pki.exemple.ca/crl/signatures.crl");
        assertThat(p.politiques()).containsEntry("pc", Path.of("pc.pdf"));
        assertThatThrownBy(() -> new PublicationProprietes(URI.create("https://pki.exemple.ca"), null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void les_certificats_publies_reunissent_les_ac_en_ligne_et_la_racine_sans_doublon() {
        var p = new PublicationProprietes(null, Map.of("racine", Path.of("racine.pem")), null);
        assertThat(p.fichiersCertificats(Map.of("signatures", SIGNATURES)))
                .containsOnly(Map.entry("signatures", Path.of("signatures.pem")), Map.entry("racine", Path.of("racine.pem")));
        var doublon = new PublicationProprietes(null, Map.of("signatures", Path.of("autre.pem")), null);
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
}
