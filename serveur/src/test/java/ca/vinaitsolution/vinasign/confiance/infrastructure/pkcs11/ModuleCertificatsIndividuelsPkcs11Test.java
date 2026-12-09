package ca.vinaitsolution.vinasign.confiance.infrastructure.pkcs11;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import ca.vinaitsolution.vinasign.signature.cle.JetonSoftHsm;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** VS-173 — clé éphémère dans SoftHSM2 : générée non extractible, certifiée, signe dans le module, puis détruite. */
class ModuleCertificatsIndividuelsPkcs11Test {

    private static final KeyPair AC = Certificats.paire("RSA");
    private static ModuleCertificatsIndividuelsPkcs11 module;

    @BeforeAll
    static void ouvrir() throws Exception {
        module = new ModuleCertificatsIndividuelsPkcs11(JetonSoftHsm.module("essai-individuels", true, false), JetonSoftHsm.PIN.toCharArray(),
                Clock.systemUTC());
    }

    private static X509Certificate certifier(byte[] demande) throws Exception {
        JcaPKCS10CertificationRequest csr = new JcaPKCS10CertificationRequest(demande);
        Instant debut = Instant.now().minusSeconds(60);
        return new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(new X500Name("CN=AC d'essai"), BigInteger.TEN,
                Date.from(debut), Date.from(debut.plusSeconds(3600)), csr.getSubject(), csr.getPublicKey())
                .build(new JcaContentSignerBuilder("SHA256withRSA").build(AC.getPrivate())));
    }

    @Test
    void la_cle_signe_dans_le_module_avec_le_certificat_delivre_puis_disparait() throws Exception {
        String etiquette = "individuel-essai-1";
        X509Certificate certificat = certifier(module.demander(etiquette, "CN=Personne Essai, C=CA"));
        module.installer(etiquette, certificat.getEncoded());

        byte[] donnees = "attributs signés".getBytes();
        Signature verification = Signature.getInstance("SHA256withECDSA");
        verification.initVerify(certificat.getPublicKey());
        verification.update(donnees);
        assertTrue(verification.verify(module.signer(etiquette, donnees)));
        ModuleCachetsPkcs11.exigerNonExtractible((java.security.PrivateKey) module.jeton().getKey(etiquette, null));

        module.detruire(etiquette);
        assertFalse(module.jeton().containsAlias(etiquette));
        IllegalStateException absente = assertThrows(IllegalStateException.class, () -> module.signer(etiquette, donnees));
        assertTrue(absente.getMessage().contains("« " + etiquette + " »"));
        module.detruire(etiquette);
    }

    @Test
    void deux_signatures_ont_deux_cles_distinctes() throws Exception {
        var a = new JcaPKCS10CertificationRequest(module.demander("individuel-essai-a", "CN=A")).getPublicKey();
        var b = new JcaPKCS10CertificationRequest(module.demander("individuel-essai-b", "CN=B")).getPublicKey();
        assertNotEquals(a, b);
        module.detruire("individuel-essai-a");
        module.detruire("individuel-essai-b");
    }
}
