package ca.vinaitsolution.vinasign.signature.cle;

import ca.vinaitsolution.vinasign.signature.application.port.CleDeSignature;
import ca.vinaitsolution.vinasign.signature.infrastructure.cle.ClePkcs11;
import java.util.List;
import org.junit.jupiter.api.Nested;

/** Contrat du port exécuté contre l'adaptateur PKCS#11, sur SoftHSM2 (VS-152) : même comportement que PKCS#12 et Key Vault. */
class ClesPkcs11ContratTest {

    static CleDeSignature cle(String algorithme) throws Exception {
        JetonSoftHsm jeton = new JetonSoftHsm(algorithme, false);
        return new ClePkcs11(jeton.configuration, JetonSoftHsm.PIN.toCharArray(), jeton.etiquette, List.of(jeton.certificat));
    }

    @Nested
    class Ec extends ContratCleDeSignature {
        @Override
        protected CleDeSignature cle() throws Exception {
            return ClesPkcs11ContratTest.cle("EC");
        }
    }

    @Nested
    class Rsa extends ContratCleDeSignature {
        @Override
        protected CleDeSignature cle() throws Exception {
            return ClesPkcs11ContratTest.cle("RSA");
        }
    }
}
