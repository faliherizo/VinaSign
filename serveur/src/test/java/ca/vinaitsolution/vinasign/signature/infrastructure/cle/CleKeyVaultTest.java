package ca.vinaitsolution.vinasign.signature.infrastructure.cle;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import com.azure.security.keyvault.keys.cryptography.CryptographyClient;
import com.azure.security.keyvault.keys.cryptography.models.SignResult;
import com.azure.security.keyvault.keys.cryptography.models.SignatureAlgorithm;
import com.azure.security.keyvault.keys.models.KeyProperties;
import com.azure.security.keyvault.keys.models.KeyType;
import com.azure.security.keyvault.keys.models.KeyVaultKey;
import java.security.KeyPair;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.util.List;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1Sequence;
import org.junit.jupiter.api.Test;

/** Règles de la clé de cachet en HSM (VS-031), sans Key Vault : clé exportable ou de type inconnu refusées, signature ECDSA en DER. */
class CleKeyVaultTest {

    private static CryptographyClient client(Boolean exportable, KeyType type) {
        KeyProperties proprietes = mock(KeyProperties.class);
        when(proprietes.isExportable()).thenReturn(exportable);
        KeyVaultKey cle = mock(KeyVaultKey.class);
        when(cle.getProperties()).thenReturn(proprietes);
        when(cle.getKeyType()).thenReturn(type);
        CryptographyClient c = mock(CryptographyClient.class);
        when(c.getKey()).thenReturn(cle);
        return c;
    }

    @Test
    void une_cle_exportable_ou_sans_certificat_est_refusee_au_demarrage() {
        List<X509Certificate> chaine = List.of(mock(X509Certificate.class));
        assertTrue(assertThrows(IllegalStateException.class, () -> new CleKeyVault(client(true, KeyType.RSA_HSM), chaine)).getMessage()
                .contains("exportable"));
        assertThrows(IllegalStateException.class, () -> new CleKeyVault(client(false, KeyType.RSA_HSM), List.of()));
        assertThrows(IllegalStateException.class, () -> new CleKeyVault(client(null, KeyType.EC_HSM), null));
    }

    @Test
    void un_certificat_qui_correspond_a_la_cle_est_accepte() {
        KeyPair paire = Certificats.paire("RSA");
        List<X509Certificate> chaine = List.of(Certificats.pour(paire.getPublic()));
        assertEquals(chaine, new CleKeyVault(signant(KeyType.RSA_HSM, paire), chaine).chaine());
    }

    @Test
    void le_certificat_d_une_autre_cle_est_refuse_au_demarrage() {
        CryptographyClient coffre = signant(KeyType.RSA_HSM, Certificats.paire("RSA"));
        for (String algorithme : List.of("RSA", "EC")) {
            List<X509Certificate> autre = List.of(Certificats.pour(Certificats.paire(algorithme).getPublic()));
            assertTrue(assertThrows(IllegalStateException.class, () -> new CleKeyVault(coffre, autre)).getMessage()
                    .contains("ne correspond pas"), algorithme);
        }
    }

    @Test
    void sans_le_droit_de_signer_le_demarrage_echoue() {
        KeyPair paire = Certificats.paire("RSA");
        CryptographyClient coffre = client(false, KeyType.RSA_HSM);
        when(coffre.sign(any(), any())).thenThrow(new IllegalStateException("403"));
        List<X509Certificate> chaine = List.of(Certificats.pour(paire.getPublic()));
        assertThrows(IllegalStateException.class, () -> new CleKeyVault(coffre, chaine));
    }

    /** Coffre qui signe réellement l'empreinte reçue, comme RS256 : PKCS#1 v1.5 sur le DigestInfo. */
    static CryptographyClient signant(KeyType type, KeyPair paire) {
        CryptographyClient c = client(false, type);
        when(c.sign(eq(SignatureAlgorithm.RS256), any())).thenAnswer(appel -> {
            Signature s = Signature.getInstance("NONEwithRSA");
            s.initSign(paire.getPrivate());
            s.update(ClePkcs12.digestInfo(appel.getArgument(1)));
            return new SignResult(s.sign(), SignatureAlgorithm.RS256, "cle");
        });
        return c;
    }

    @Test
    void seuls_rsa_et_ec_sont_pris_en_charge() {
        assertThrows(IllegalStateException.class, () -> CleKeyVault.algorithme(KeyType.OCT));
        assertThrows(IllegalStateException.class, () -> CleKeyVault.algorithme(KeyType.OCT_HSM));
    }

    @Test
    void la_signature_brute_r_s_est_encodee_en_der() {
        byte[] brute = new byte[64];
        brute[0] = (byte) 0x80;
        brute[63] = 1;
        ASN1Sequence seq = ASN1Sequence.getInstance(CleKeyVault.der(brute));
        assertEquals(new java.math.BigInteger(1, java.util.Arrays.copyOfRange(brute, 0, 32)), ((ASN1Integer) seq.getObjectAt(0)).getValue(),
                "bit de poids fort : zéro de tête ajouté, valeur positive");
        assertEquals(java.math.BigInteger.ONE, ((ASN1Integer) seq.getObjectAt(1)).getValue());
    }
}
