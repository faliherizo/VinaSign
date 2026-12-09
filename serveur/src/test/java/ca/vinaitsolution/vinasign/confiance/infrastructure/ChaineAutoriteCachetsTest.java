package ca.vinaitsolution.vinasign.confiance.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import java.security.cert.X509Certificate;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/** VS-171 : la chaîne de l'AC jointe aux signatures par cachet d'organisation vient de la configuration, en PEM. */
class ChaineAutoriteCachetsTest {

    private static String pem(X509Certificate certificat) throws Exception {
        return "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder().encodeToString(certificat.getEncoded()) + "\n-----END CERTIFICATE-----\n";
    }

    @Test
    void sans_chaine_configuree_seul_le_certificat_du_cachet_est_joint() {
        assertThat(CachetsOrganisationConfiguration.certificats(null)).isEmpty();
        assertThat(CachetsOrganisationConfiguration.certificats("  ")).isEmpty();
    }

    @Test
    void la_chaine_garde_l_ordre_de_la_configuration() throws Exception {
        X509Certificate emettrice = Certificats.pour(Certificats.paire("EC").getPublic());
        X509Certificate racine = Certificats.autorite();
        assertThat(CachetsOrganisationConfiguration.certificats(pem(emettrice) + pem(racine))).containsExactly(emettrice, racine);
    }

    @Test
    void une_chaine_illisible_nomme_la_propriete_a_corriger() {
        String pem = "-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----\n";
        assertThat(assertThrows(IllegalStateException.class, () -> CachetsOrganisationConfiguration.certificats(pem)).getMessage())
                .contains("vinasign.confiance.cachets.chaine-autorite");
    }
}
