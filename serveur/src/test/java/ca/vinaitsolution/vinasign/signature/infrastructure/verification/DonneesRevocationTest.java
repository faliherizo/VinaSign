package ca.vinaitsolution.vinasign.signature.infrastructure.verification;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.signature.domain.validation.ConstatsSignature.Statut;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.CRLReason;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.X509v2CRLBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CRLConverter;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cert.ocsp.BasicOCSPResp;
import org.bouncycastle.cert.ocsp.CertificateID;
import org.bouncycastle.cert.ocsp.CertificateStatus;
import org.bouncycastle.cert.ocsp.RevokedStatus;
import org.bouncycastle.cert.ocsp.UnknownStatus;
import org.bouncycastle.cert.ocsp.jcajce.JcaBasicOCSPRespBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.junit.jupiter.api.Test;

/**
 * VS-192 : le statut d'un certificat n'est lu que dans les données du document, et seulement si elles sont signées par
 * son émetteur ou par un délégué OCSP de celui-ci. Toute donnée illisible ou étrangère est ignorée.
 */
class DonneesRevocationTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-06T12:00:00Z");
    private static final KeyPairGenerator GENERATEUR = generateur();

    private final KeyPair cleCa = GENERATEUR.generateKeyPair();
    private final X509Certificate ca = certificat("CN=AC", cleCa, "CN=AC", cleCa, null);
    private final KeyPair cleCachet = GENERATEUR.generateKeyPair();
    private final X509Certificate cachet = certificat("CN=Cachet", cleCachet, "CN=AC", cleCa, null);

    private static KeyPairGenerator generateur() {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(256);
            return g;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static X509Certificate certificat(String sujet, KeyPair cle, String emetteur, KeyPair cleEmetteur, KeyPurposeId usage) {
        try {
            var b = new JcaX509v3CertificateBuilder(new X500Name(emetteur), BigInteger.valueOf(System.nanoTime()), new Date(0),
                    new Date(4102444800000L), new X500Name(sujet), cle.getPublic());
            if (usage != null) {
                b.addExtension(Extension.extendedKeyUsage, false, new ExtendedKeyUsage(usage));
            }
            return new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder("SHA256withECDSA").build(cleEmetteur.getPrivate())));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private X509CRL crl(KeyPair signataire, BigInteger revoque) throws Exception {
        X509v2CRLBuilder b = new X509v2CRLBuilder(new X500Name("CN=AC"), Date.from(MAINTENANT));
        if (revoque != null) {
            b.addCRLEntry(revoque, Date.from(Instant.parse("2026-03-01T00:00:00Z")), CRLReason.keyCompromise);
        }
        return new JcaX509CRLConverter().getCRL(b.build(new JcaContentSignerBuilder("SHA256withECDSA").build(signataire.getPrivate())));
    }

    private BasicOCSPResp ocsp(KeyPair signataire, X509Certificate[] joints, BigInteger numero, CertificateStatus statut) throws Exception {
        var calcul = new JcaDigestCalculatorProviderBuilder().build().get(CertificateID.HASH_SHA1);
        var b = new JcaBasicOCSPRespBuilder(signataire.getPublic(), calcul);
        b.addResponse(new CertificateID(calcul, new JcaX509CertificateHolder(ca), numero), statut);
        X509CertificateHolder[] titulaires = new X509CertificateHolder[joints.length];
        for (int i = 0; i < joints.length; i++) {
            titulaires[i] = new JcaX509CertificateHolder(joints[i]);
        }
        return b.build(new JcaContentSignerBuilder("SHA256withECDSA").build(signataire.getPrivate()), titulaires, Date.from(MAINTENANT));
    }

    private Statut statut(List<X509CRL> listes, List<BasicOCSPResp> reponses) {
        return new DonneesRevocation(List.of(ca), listes, reponses).statut(cachet, List.of());
    }

    @Test
    void un_document_sans_dss_ou_au_dss_illisible_n_apporte_rien() throws Exception {
        try (PDDocument doc = new PDDocument()) {
            DonneesRevocation sans = DonneesRevocation.de(doc);
            assertThat(sans.certificats()).isEmpty();
            assertThat(sans.statut(cachet, List.of(ca))).isEqualTo(Statut.inconnu());

            COSDictionary dss = new COSDictionary();
            COSArray illisibles = new COSArray();
            illisibles.add(COSInteger.ONE);
            var flux = doc.getDocument().createCOSStream();
            try (var sortie = flux.createOutputStream()) {
                sortie.write(new byte[] {1, 2, 3});
            }
            illisibles.add(flux);
            dss.setItem(COSName.getPDFName("Certs"), illisibles);
            dss.setItem(COSName.getPDFName("CRLs"), illisibles);
            dss.setItem(COSName.getPDFName("OCSPs"), COSInteger.ONE);
            doc.getDocumentCatalog().getCOSObject().setItem(COSName.getPDFName("DSS"), dss);
            DonneesRevocation lu = DonneesRevocation.de(doc);
            assertThat(lu.certificats()).isEmpty();
            assertThat(lu.statut(cachet, List.of(ca))).isEqualTo(Statut.inconnu());
        }
    }

    @Test
    void sans_emetteur_connu_ou_sans_donnee_de_l_emetteur_le_statut_est_inconnu() throws Exception {
        assertThat(new DonneesRevocation(List.of(), List.of(crl(cleCa, null)), List.of()).statut(cachet, List.of())).isEqualTo(Statut.inconnu());
        assertThat(statut(List.of(), List.of())).isEqualTo(Statut.inconnu());
        KeyPair usurpateur = GENERATEUR.generateKeyPair();
        assertThat(statut(List.of(crl(usurpateur, cachet.getSerialNumber())), List.of())).as("CRL au bon nom, mauvaise clé").isEqualTo(Statut.inconnu());
        X509Certificate homonyme = certificat("CN=AC", usurpateur, "CN=AC", usurpateur, null);
        assertThat(new DonneesRevocation(List.of(homonyme, ca), List.of(crl(cleCa, null)), List.of()).statut(cachet, List.of()))
                .as("un homonyme de l'émetteur est écarté par sa clé").isEqualTo(Statut.bon());
    }

    @Test
    void une_crl_de_l_emetteur_donne_bon_ou_revoque() throws Exception {
        assertThat(statut(List.of(crl(cleCa, BigInteger.TEN)), List.of())).isEqualTo(Statut.bon());
        assertThat(statut(List.of(crl(cleCa, cachet.getSerialNumber())), List.of())).isEqualTo(Statut.revoque(Instant.parse("2026-03-01T00:00:00Z")));
    }

    @Test
    void une_reponse_ocsp_de_l_emetteur_ou_de_son_delegue_compte_et_la_plus_ancienne_revocation_l_emporte() throws Exception {
        assertThat(statut(List.of(), List.of(ocsp(cleCa, new X509Certificate[0], cachet.getSerialNumber(), CertificateStatus.GOOD)))).isEqualTo(Statut.bon());
        KeyPair cleDelegue = GENERATEUR.generateKeyPair();
        X509Certificate delegue = certificat("CN=OCSP", cleDelegue, "CN=AC", cleCa, KeyPurposeId.id_kp_OCSPSigning);
        Date tot = Date.from(Instant.parse("2026-01-01T00:00:00Z"));
        BasicOCSPResp revoque = ocsp(cleDelegue, new X509Certificate[] {delegue}, cachet.getSerialNumber(), new RevokedStatus(tot, CRLReason.keyCompromise));
        assertThat(statut(List.of(crl(cleCa, cachet.getSerialNumber())), List.of(revoque))).isEqualTo(Statut.revoque(tot.toInstant()));
    }

    @Test
    void une_reponse_ocsp_etrangere_inconnue_ou_d_un_delegue_non_habilite_est_ignoree() throws Exception {
        assertThat(statut(List.of(), List.of(ocsp(cleCa, new X509Certificate[0], BigInteger.TEN, CertificateStatus.GOOD)))).as("autre numéro").isEqualTo(Statut.inconnu());
        assertThat(statut(List.of(), List.of(ocsp(cleCa, new X509Certificate[0], cachet.getSerialNumber(), new UnknownStatus()))))
                .as("statut « inconnu »").isEqualTo(Statut.inconnu());
        KeyPair cleSans = GENERATEUR.generateKeyPair();
        X509Certificate sansUsage = certificat("CN=Sans usage", cleSans, "CN=AC", cleCa, null);
        assertThat(statut(List.of(), List.of(ocsp(cleSans, new X509Certificate[] {sansUsage}, cachet.getSerialNumber(), CertificateStatus.GOOD))))
                .as("délégué sans usage OCSPSigning").isEqualTo(Statut.inconnu());
        KeyPair cleEtranger = GENERATEUR.generateKeyPair();
        X509Certificate etranger = certificat("CN=OCSP", cleEtranger, "CN=Autre", cleEtranger, KeyPurposeId.id_kp_OCSPSigning);
        assertThat(statut(List.of(), List.of(ocsp(cleEtranger, new X509Certificate[] {etranger}, cachet.getSerialNumber(), CertificateStatus.GOOD))))
                .as("délégué d'une autre AC").isEqualTo(Statut.inconnu());
    }
}
