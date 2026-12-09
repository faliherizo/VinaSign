package ca.vinaitsolution.vinasign.confiance.infrastructure.x509;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ca.vinaitsolution.vinasign.confiance.domain.ModificationRefusee.CertificatNonAncre;
import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.cert.CertificateEncodingException;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.HexFormat;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.Test;

class LecteurAncreX509Test {

    private final LecteurAncreX509 lecteur = new LecteurAncreX509();

    private static X509Certificate ac(boolean autorite, Integer usages) throws Exception {
        KeyPair cle = Certificats.paire("EC");
        JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(new X500Name("CN=AC lecture"), BigInteger.TEN,
                new Date(), new Date(System.currentTimeMillis() + 86_400_000L), new X500Name("CN=AC lecture"), cle.getPublic());
        b.addExtension(Extension.basicConstraints, true, new BasicConstraints(autorite));
        if (usages != null) {
            b.addExtension(Extension.keyUsage, true, new KeyUsage(usages));
        }
        return new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder("SHA256withECDSA").build(cle.getPrivate())));
    }

    @Test
    void une_ac_en_der_devient_une_ancre_identifiee_par_le_sha256_de_son_der() throws Exception {
        X509Certificate ac = ac(true, KeyUsage.keyCertSign);
        var ancre = lecteur.lire(ac.getEncoded());
        assertThat(ancre.empreinte().hex()).isEqualTo(HexFormat.of().formatHex(LecteurAncreX509.sha256(ac.getEncoded())));
        assertThat(ancre.sujet()).isEqualTo("CN=AC lecture");
        assertThat(ancre.certificat()).isEqualTo(ac.getEncoded());
        assertThat(lecteur.lire(ac(true, null).getEncoded()).sujet()).as("sans keyUsage : AC par basicConstraints").isEqualTo("CN=AC lecture");
    }

    @Test
    void ce_qui_n_est_pas_une_ac_ou_n_est_pas_un_certificat_est_refuse() throws Exception {
        byte[] feuille = ac(false, KeyUsage.digitalSignature).getEncoded();
        byte[] sansSignatureCertificat = ac(true, KeyUsage.cRLSign).getEncoded();
        assertThatThrownBy(() -> lecteur.lire(feuille)).isInstanceOf(CertificatNonAncre.class).hasMessageContaining("autorité");
        assertThatThrownBy(() -> lecteur.lire(sansSignatureCertificat)).isInstanceOf(CertificatNonAncre.class);
        assertThatThrownBy(() -> lecteur.lire(new byte[] { 1, 2 })).isInstanceOf(CertificatNonAncre.class).hasMessageContaining("illisible");
    }

    @Test
    void les_echecs_d_environnement_ne_passent_pas_pour_des_refus_metier() throws Exception {
        X509Certificate casse = mock(X509Certificate.class);
        when(casse.getEncoded()).thenThrow(new CertificateEncodingException("x"));
        assertThatThrownBy(() -> LecteurAncreX509.encoder(casse)).isInstanceOf(CertificatNonAncre.class);
        assertThatThrownBy(() -> LecteurAncreX509.condenseur("SHA-inexistant")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("indisponible");
    }
}
