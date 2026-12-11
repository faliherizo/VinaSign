package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.bc;

import ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.DigestCalculatorProvider;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.bouncycastle.tsp.TimeStampRequest;
import org.bouncycastle.tsp.TimeStampRequestGenerator;
import org.bouncycastle.tsp.TimeStampResponseGenerator;
import org.bouncycastle.tsp.TimeStampTokenGenerator;

/**
 * TSA logicielle d'essai, sans module : clé EC en mémoire, certificat de TSA émis par l'AC d'essai. Elle sert à
 * éprouver les adaptateurs du journal sans SoftHSM ; VinaSign Time réel est éprouvé par AncrageIntegreTest.
 */
final class TsaLogicielle implements UnaryOperator<byte[]> {

    static final ASN1ObjectIdentifier POLITIQUE = new ASN1ObjectIdentifier("1.3.6.1.4.1.32473.1.2");

    final CertificatsDEssai certificats;
    final KeyPair cles;
    final X509Certificate certificat;
    /** Instant mis dans les jetons, à la seconde. */
    Instant instant = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    TsaLogicielle(CertificatsDEssai certificats) throws Exception {
        this(certificats, Instant.now().minusSeconds(60), Instant.now().plusSeconds(86_400));
    }

    TsaLogicielle(CertificatsDEssai certificats, Instant debut, Instant fin) throws Exception {
        this.certificats = certificats;
        this.cles = paire();
        this.certificat = certificats.tsa(cles.getPublic(), true, debut, fin);
        this.chaine = List.of(certificat, certificats.ac.certificat());
    }

    /** TSA dont le certificat est émis par une AC intermédiaire : la chaîne portée par les jetons la contient. */
    TsaLogicielle(CertificatsDEssai certificats, KeyPair cles, List<X509Certificate> chaine) {
        this.certificats = certificats;
        this.cles = cles;
        this.certificat = chaine.get(0);
        this.chaine = List.copyOf(chaine);
    }

    private final List<X509Certificate> chaine;

    static KeyPair paire() throws Exception {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("EC");
        generateur.initialize(new ECGenParameterSpec("secp256r1"));
        return generateur.generateKeyPair();
    }

    List<X509Certificate> chaine() {
        return chaine;
    }

    /** Réponse RFC 3161 à une demande DER, comme le ferait VinaSign Time. */
    @Override
    public byte[] apply(byte[] demande) {
        try {
            return new TimeStampResponseGenerator(generateur(cles.getPrivate()), Set.of(NISTObjectIdentifiers.id_sha256))
                    .generate(new TimeStampRequest(demande), BigInteger.TEN, Date.from(instant)).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Jeton direct, sans contrôle de la demande : algorithme, présence des certificats et clé de signature au choix. */
    byte[] jeton(byte[] empreinte, ASN1ObjectIdentifier algorithme, boolean certificats, PrivateKey signataire) throws Exception {
        TimeStampRequestGenerator demandes = new TimeStampRequestGenerator();
        demandes.setCertReq(certificats);
        return generateur(signataire).generate(demandes.generate(algorithme, empreinte), BigInteger.TWO, Date.from(instant)).getEncoded();
    }

    byte[] jeton(byte[] empreinte) throws Exception {
        return jeton(empreinte, NISTObjectIdentifiers.id_sha256, true, cles.getPrivate());
    }

    private TimeStampTokenGenerator generateur(PrivateKey signataire) throws Exception {
        DigestCalculatorProvider condenses = new JcaDigestCalculatorProviderBuilder().build();
        // signingTime à l'instant du jeton : un certificat expiré depuis reste vérifiable à cet instant.
        java.util.Hashtable<ASN1ObjectIdentifier, org.bouncycastle.asn1.cms.Attribute> attributs = new java.util.Hashtable<>();
        attributs.put(org.bouncycastle.asn1.cms.CMSAttributes.signingTime, new org.bouncycastle.asn1.cms.Attribute(
                org.bouncycastle.asn1.cms.CMSAttributes.signingTime,
                new org.bouncycastle.asn1.DERSet(new org.bouncycastle.asn1.cms.Time(Date.from(instant)))));
        var signature = new JcaSignerInfoGeneratorBuilder(condenses)
                .setSignedAttributeGenerator(new org.bouncycastle.cms.DefaultSignedAttributeTableGenerator(
                        new org.bouncycastle.asn1.cms.AttributeTable(attributs)))
                .build(new JcaContentSignerBuilder("SHA256withECDSA").build(signataire), certificat);
        TimeStampTokenGenerator generateur = new TimeStampTokenGenerator(signature,
                condenses.get(new AlgorithmIdentifier(NISTObjectIdentifiers.id_sha256)), POLITIQUE);
        generateur.addCertificates(new JcaCertStore(chaine()));
        return generateur;
    }
}
