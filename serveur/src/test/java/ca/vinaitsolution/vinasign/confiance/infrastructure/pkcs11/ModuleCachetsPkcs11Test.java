package ca.vinaitsolution.vinasign.confiance.infrastructure.pkcs11;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import ca.vinaitsolution.vinasign.signature.cle.JetonSoftHsm;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.Signature;
import java.time.Clock;
import java.util.UUID;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.junit.jupiter.api.Test;

/**
 * VS-171 — clés des cachets d'organisation dans SoftHSM2 : clé non extractible exigée, étiquette jamais réutilisée,
 * certificat installé seulement s'il porte la clé de l'étiquette.
 */
class ModuleCachetsPkcs11Test {

    private static ModuleCachetsPkcs11 module(boolean sensible, boolean extractible) throws Exception {
        return new ModuleCachetsPkcs11(JetonSoftHsm.module("essai-cachets", sensible, extractible), JetonSoftHsm.PIN.toCharArray(), Clock.systemUTC());
    }

    @Test
    void la_demande_porte_le_sujet_et_une_reprise_garde_la_meme_cle() throws Exception {
        ModuleCachetsPkcs11 m = module(true, false);
        String etiquette = "cachet-" + UUID.randomUUID();
        PKCS10CertificationRequest csr = new PKCS10CertificationRequest(m.demander(etiquette, "CN=Nord\\, Est,O=Nord"));
        assertEquals("CN=Nord\\, Est,O=Nord", csr.getSubject().toString());
        assertTrue(csr.isSignatureValid(new JcaContentVerifierProviderBuilder().build(csr.getSubjectPublicKeyInfo())));
        PKCS10CertificationRequest reprise = new PKCS10CertificationRequest(m.demander(etiquette, "CN=Nord\\, Est,O=Nord"));
        assertEquals(csr.getSubjectPublicKeyInfo(), reprise.getSubjectPublicKeyInfo(), "dépôt repris après un échec : même clé, jamais une autre");
        assertTrue(reprise.isSignatureValid(new JcaContentVerifierProviderBuilder().build(reprise.getSubjectPublicKeyInfo())));
    }

    @Test
    void un_certificat_d_une_autre_cle_ou_une_etiquette_inconnue_sont_refuses() throws Exception {
        ModuleCachetsPkcs11 m = module(true, false);
        String etiquette = "cachet-" + UUID.randomUUID();
        m.demander(etiquette, "CN=Nord");
        byte[] autre = Certificats.pour(Certificats.paire("EC").getPublic()).getEncoded();
        assertTrue(assertThrows(IllegalStateException.class, () -> m.installer(etiquette, autre)).getMessage().contains("ne porte pas la clé"));
        assertTrue(assertThrows(IllegalStateException.class, () -> m.installer("cachet-" + UUID.randomUUID(), autre)).getMessage().contains("Aucune clé"));
        assertEquals("Installation du certificat du cachet refusée par le module.",
                assertThrows(IllegalStateException.class, () -> m.installer(etiquette, new byte[] {1})).getMessage());
    }

    @Test
    void une_cle_generee_extractible_ou_non_sensible_est_refusee() throws Exception {
        assertTrue(assertThrows(IllegalStateException.class, () -> module(false, true).demander("cachet-" + UUID.randomUUID(), "CN=a"))
                .getMessage().contains("extractible"));
        assertTrue(assertThrows(IllegalStateException.class, () -> module(false, false).demander("cachet-" + UUID.randomUUID(), "CN=a"))
                .getMessage().contains("extractible"), "non sensible mais non extractible");
        assertThrows(IllegalStateException.class, () -> ModuleCachetsPkcs11.exigerNonExtractible(Certificats.paire("EC").getPrivate()),
                "clé logicielle");
    }

    @Test
    void un_module_inaccessible_est_refuse_et_le_pin_efface() {
        char[] pin = "1234".toCharArray();
        assertEquals("Module PKCS#11 des cachets d'organisation inaccessible.", assertThrows(IllegalStateException.class,
                () -> new ModuleCachetsPkcs11(Path.of("/inexistant/module.cfg"), pin, Clock.systemUTC())).getMessage());
        assertArrayEquals(new char[4], pin);
    }

    @Test
    void une_signature_refusee_par_le_module_est_une_erreur_explicite() {
        var signataire = new SignataireEcDuModule(java.security.Security.getProvider("SunEC"), Certificats.paire("RSA").getPrivate());
        assertEquals("1.2.840.10045.4.3.2", signataire.getAlgorithmIdentifier().getAlgorithm().getId());
        assertEquals("Signature par le module PKCS#11 impossible.", assertThrows(IllegalStateException.class, signataire::getSignature).getMessage());
    }

    /** VS-171 : la clé du cachet émis signe l'empreinte calculée par l'appelant ; le résultat se vérifie sur le document. */
    @Test
    void la_cle_du_cachet_signe_une_empreinte_verifiable_sur_le_document() throws Exception {
        ModuleCachetsPkcs11 m = module(true, false);
        String etiquette = "cachet-" + UUID.randomUUID();
        PKCS10CertificationRequest csr = new PKCS10CertificationRequest(m.demander(etiquette, "CN=Nord"));
        byte[] document = "facture 42".getBytes(java.nio.charset.StandardCharsets.UTF_8);

        byte[] signature = m.signerEmpreinte(etiquette, MessageDigest.getInstance("SHA-256").digest(document));

        Signature verification = Signature.getInstance("SHA256withECDSA");
        verification.initVerify(java.security.KeyFactory.getInstance("EC")
                .generatePublic(new java.security.spec.X509EncodedKeySpec(csr.getSubjectPublicKeyInfo().getEncoded())));
        verification.update(document);
        assertTrue(verification.verify(signature), "ECDSA DER sur SHA-256 du document");
        assertTrue(assertThrows(IllegalStateException.class, () -> m.signerEmpreinte("cachet-" + UUID.randomUUID(), new byte[32]))
                .getMessage().contains("Aucune clé"));
    }
}
