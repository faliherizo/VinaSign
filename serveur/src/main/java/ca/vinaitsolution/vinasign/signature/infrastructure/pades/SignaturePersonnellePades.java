package ca.vinaitsolution.vinasign.signature.infrastructure.pades;

import ca.vinaitsolution.vinasign.commun.application.port.CertificatsIndividuels;
import ca.vinaitsolution.vinasign.commun.application.port.IdentitesVerifiees;
import ca.vinaitsolution.vinasign.commun.application.port.SignaturePersonnelle;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteSignataire;
import ca.vinaitsolution.vinasign.commun.domain.IdentiteVerifiee;
import ca.vinaitsolution.vinasign.commun.domain.SignaturePersonnelleRefusee;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.util.Calendar;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.asn1.x500.X500NameBuilder;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.SignerInfoGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.DefaultSignatureAlgorithmIdentifierFinder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

/**
 * Signature PAdES personnelle d'un signataire (VS-130, VS-ADR-013), avec un certificat individuel éphémère émis sur son
 * identité vérifiée (VS-173). Elle est ajoutée en révision incrémentale : les révisions et signatures précédentes restent
 * intactes, et le cachet de la finalisation s'ajoute par-dessus. Signature CMS CAdES (ESS signing-certificate-v2),
 * horodatée quand une autorité est configurée (PAdES-B-T), sinon PAdES-B-B ; les données de validation viennent avec le
 * cachet (B-LT, B-LTA).
 */
public class SignaturePersonnellePades implements SignaturePersonnelle {

    static final String ALGORITHME = "SHA256withECDSA";

    private final IdentitesVerifiees identites;
    private final CertificatsIndividuels certificats;
    private final AutoritesHorodatage autorites;
    private final Clock horloge;

    /** @param urlHorodatage autorités RFC 3161 dans l'ordre de préférence ; vide : sans horodatage de signature */
    public SignaturePersonnellePades(IdentitesVerifiees identites, CertificatsIndividuels certificats, String urlHorodatage, Clock horloge) {
        this.identites = identites;
        this.certificats = certificats;
        this.autorites = AutoritesHorodatage.depuis(urlHorodatage, horloge);
        this.horloge = horloge;
    }

    @Override
    public byte[] signer(IdentiteSignataire signataire, String nom, byte[] pdf) {
        IdentiteVerifiee identite = identites.fraiche(signataire).orElseThrow(SignaturePersonnelleRefusee::perimee);
        return certificats.avec(sujet(nom), identite, cle -> signerPdf(pdf, nom, cle));
    }

    /** Nom distinctif du certificat : le nom du signataire, échappé (virgules, signes) par BouncyCastle. */
    static String sujet(String nom) {
        return new X500NameBuilder(BCStyle.INSTANCE).addRDN(BCStyle.CN, nom).build().toString();
    }

    private byte[] signerPdf(byte[] pdf, String nom, CertificatsIndividuels.CleIndividuelle cle) {
        X509Certificate certificat = OperationCms.executer("Lecture du certificat individuel", () -> (X509Certificate) CertificateFactory
                .getInstance("X.509").generateCertificate(new ByteArrayInputStream(cle.certificat())));
        PDSignature signature = new PDSignature();
        signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
        signature.setSubFilter(PDSignature.SUBFILTER_ETSI_CADES_DETACHED);
        signature.setName(nom);
        Calendar quand = Calendar.getInstance();
        quand.setTimeInMillis(horloge.millis());
        signature.setSignDate(quand);
        return CachetPades.incrementer(pdf, signature, contenu -> cms(IOUtils.toByteArray(contenu), certificat, cle));
    }

    private byte[] cms(byte[] contenu, X509Certificate certificat, CertificatsIndividuels.CleIndividuelle cle) {
        return OperationCms.executer("Signature CMS personnelle", () -> {
            SignerInfoGenerator info = new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
                    .setSignedAttributeGenerator(CachetPades.attributs(certificat, true)).build(new SignataireEphemere(cle), certificat);
            CMSSignedDataGenerator generateur = new CMSSignedDataGenerator();
            generateur.addSignerInfoGenerator(info);
            generateur.addCertificate(new JcaX509CertificateHolder(certificat));
            CMSSignedData signe = generateur.generate(new CMSProcessableByteArray(contenu), false);
            return (autorites.existe() ? CachetPades.horodater(signe, autorites) : signe).getEncoded();
        });
    }

    /** Les attributs signés passent par la clé du module, qui calcule elle-même l'empreinte (ECDSA SHA-256). */
    private static final class SignataireEphemere implements ContentSigner {

        private final CertificatsIndividuels.CleIndividuelle cle;
        private final ByteArrayOutputStream donnees = new ByteArrayOutputStream();

        SignataireEphemere(CertificatsIndividuels.CleIndividuelle cle) {
            this.cle = cle;
        }

        @Override
        public AlgorithmIdentifier getAlgorithmIdentifier() {
            return new DefaultSignatureAlgorithmIdentifierFinder().find(ALGORITHME);
        }

        @Override
        public OutputStream getOutputStream() {
            return donnees;
        }

        @Override
        public byte[] getSignature() {
            return cle.signer(donnees.toByteArray());
        }
    }
}
