package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class PublicationDomaineTest {

    private static final Instant FIN = Instant.parse("2037-01-01T00:00:00Z");

    @Test
    void les_adresses_d_une_ac_derivent_de_la_base_avec_ou_sans_prefixe() {
        PointsDePublication points = new PointsDePublication(AdressePublication.de("http://pki.exemple.ca"));
        assertThat(points.certificat("signatures")).hasToString("http://pki.exemple.ca/ac/signatures.cer");
        assertThat(points.crl("signatures")).hasToString("http://pki.exemple.ca/crl/signatures.crl");
        PointsDePublication prefixe = new PointsDePublication(AdressePublication.de("http://pki.exemple.ca/vina/"));
        assertThat(prefixe.base()).hasToString("http://pki.exemple.ca/vina");
        assertThat(prefixe.crl("racine")).hasToString("http://pki.exemple.ca/vina/crl/racine.crl");
        assertThat(new PointsDePublication(AdressePublication.de("http://pki.exemple.ca/")).base())
                .hasToString("http://pki.exemple.ca");
        assertThatThrownBy(() -> new PointsDePublication(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void un_code_publie_tient_dans_une_partie_de_chemin_sans_encodage() {
        assertThat(PointsDePublication.exigerCode("a")).isEqualTo("a");
        assertThat(PointsDePublication.exigerCode("ac-2027")).isEqualTo("ac-2027");
        assertThat(PointsDePublication.exigerCode("a".repeat(60))).hasSize(60);
        for (String refuse : new String[] { null, "", "-ac", "ac-", "AC", "a/b", "a.b", "a%2F", "a".repeat(61) }) {
            assertThatThrownBy(() -> PointsDePublication.exigerCode(refuse)).as(String.valueOf(refuse))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("minuscules");
        }
    }

    @Test
    void l_empreinte_est_le_sha256_du_der_et_le_der_est_copie() {
        byte[] der = "abc".getBytes(StandardCharsets.US_ASCII);
        CertificatAc ac = new CertificatAc("racine", der, "CN=Racine", FIN);
        assertThat(ac.empreinte()).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        der[0] = 'x';
        ac.der()[1] = 'y';
        assertThat(ac.der()).asString(StandardCharsets.US_ASCII).isEqualTo("abc");
    }

    @Test
    void un_certificat_publie_a_un_code_un_der_un_sujet_et_une_fin() {
        byte[] der = { 1 };
        assertThatThrownBy(() -> new CertificatAc("Racine", der, "CN=x", FIN)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CertificatAc("racine", null, "CN=x", FIN)).hasMessageContaining("vide");
        assertThatThrownBy(() -> new CertificatAc("racine", new byte[0], "CN=x", FIN)).hasMessageContaining("vide");
        assertThatThrownBy(() -> new CertificatAc("racine", der, null, FIN)).hasMessageContaining("sujet");
        assertThatThrownBy(() -> new CertificatAc("racine", der, "CN=x", null)).hasMessageContaining("fin");
        assertThat(new CertificatAc("racine", der, "CN=x", FIN).fin()).isEqualTo(FIN);
    }

    @Test
    void un_algorithme_absent_de_la_jvm_est_une_erreur_d_environnement() {
        assertThatThrownBy(() -> CertificatAc.condenseur("SHA-inexistant")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SHA-inexistant indisponible");
    }

    @Test
    void une_politique_publiee_porte_l_empreinte_et_la_taille_de_son_pdf() {
        PolitiquePubliee pc = PolitiquePubliee.de("pc", "abc".getBytes(StandardCharsets.US_ASCII), Optional.of("1.0"),
                Optional.of(LocalDate.of(2027, 5, 28)));
        assertThat(pc.empreinteSha256()).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(pc.taille()).isEqualTo(3);
        assertThat(pc.version()).hasValue("1.0");
        assertThat(pc.date()).hasValue(LocalDate.of(2027, 5, 28));
    }

    @Test
    void une_politique_publiee_a_un_code_une_empreinte_hexadecimale_et_un_contenu() {
        String hex = "ab".repeat(32);
        Optional<String> v = Optional.empty();
        Optional<LocalDate> d = Optional.empty();
        assertThat(new PolitiquePubliee("pc", v, d, hex, 1).taille()).isEqualTo(1);
        assertThatThrownBy(() -> new PolitiquePubliee("PC", v, d, hex, 1)).hasMessageContaining("minuscules");
        assertThatThrownBy(() -> new PolitiquePubliee("pc", null, d, hex, 1)).hasMessageContaining("version");
        assertThatThrownBy(() -> new PolitiquePubliee("pc", v, null, hex, 1)).hasMessageContaining("date");
        for (String refusee : new String[] { null, "ab".repeat(31), "ab".repeat(33), "zz".repeat(32) }) {
            assertThatThrownBy(() -> new PolitiquePubliee("pc", v, d, refusee, 1)).as(String.valueOf(refusee))
                    .hasMessageContaining("64 caractères");
        }
        assertThatThrownBy(() -> new PolitiquePubliee("pc", v, d, hex, 0)).hasMessageContaining("vide");
    }
}
