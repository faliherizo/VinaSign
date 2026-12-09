package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.KeyPairGenerator;
import java.security.Security;

import org.junit.jupiter.api.Test;

class SignataireDuModuleTest {

    @Test
    void seuls_les_condenses_sha2_sont_acceptes() throws Exception {
        var cle = new ClePkcs11(Security.getProvider("SunEC"), KeyPairGenerator.getInstance("EC").generateKeyPair().getPrivate());
        for (String refuse : new String[] { "SHA-1", "MD5", "SHA-224", "sha-256" }) {
            assertThatThrownBy(() -> new SignataireDuModule(cle, refuse)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("SHA-256, SHA-384 ou SHA-512");
        }
        assertThat(new SignataireDuModule(cle, "SHA-384").getAlgorithmIdentifier().getAlgorithm().getId())
                .isEqualTo("1.2.840.10045.4.3.3");
    }
}
