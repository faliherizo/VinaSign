package ca.vinaitsolution.vinasign.spike.icp;

import java.math.BigInteger;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AccessDescription;
import org.bouncycastle.asn1.x509.AuthorityInformationAccess;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.CRLDistPoint;
import org.bouncycastle.asn1.x509.CertificatePolicies;
import org.bouncycastle.asn1.x509.DistributionPoint;
import org.bouncycastle.asn1.x509.DistributionPointName;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.asn1.x509.PolicyInformation;
import org.bouncycastle.asn1.ocsp.OCSPObjectIdentifiers;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

/**
 * Profils de certificats de l'ICP d'essai (RFC 5280, ETSI EN 319 412, EN 319 422 pour la TSA). Politiques sous le
 * numéro d'entreprise IANA réservé à la documentation (32473, RFC 5612), de la forme qu'aura celui de Vina.
 * Deux essais écartés : 2.25.&lt;UUID&gt; (arc de plus de 32 bits) et 2.999 (second arc supérieur à 39), tous deux
 * refusés par pkilint, donc à risque chez d'autres vérificateurs.
 */
final class Profils {

    static final ASN1ObjectIdentifier POLITIQUE_ICP = new ASN1ObjectIdentifier("1.3.6.1.4.1.32473.1.1");
    static final ASN1ObjectIdentifier POLITIQUE_TSA = new ASN1ObjectIdentifier("1.3.6.1.4.1.32473.1.2");

    enum Role { RACINE, AC_EMETTRICE, TSA, OCSP, CACHET }

    private final SecureRandom alea = new SecureRandom();
    private final String base;
    private final JcaX509ExtensionUtils utilitaires;

    Profils(String base) throws Exception {
        this.base = base;
        this.utilitaires = new JcaX509ExtensionUtils();
    }

    /** Numéro de série positif de 127 bits : imprévisible, sous la limite de 20 octets (RFC 5280, § 4.1.2.2). */
    BigInteger numeroSerie() {
        return new BigInteger(127, alea).setBit(126);
    }

    X509Certificate emettre(Role role, String nomCommun, String nomFichierEmetteur, PublicKey cle,
                            X509Certificate emetteur, PrivateKey cleEmetteur, Provider signataire, Duration validite)
            throws Exception {
        X500Name sujet = new X500Name("C=CA,O=Vina IT Solution (ESSAI),CN=" + nomCommun);
        X500Name nomEmetteur = emetteur == null ? sujet : X500Name.getInstance(emetteur.getSubjectX500Principal().getEncoded());
        Instant maintenant = Instant.now();
        X509v3CertificateBuilder constructeur = new JcaX509v3CertificateBuilder(nomEmetteur, numeroSerie(),
                Date.from(maintenant.minusSeconds(60)), Date.from(maintenant.plus(validite)), sujet, cle);
        constructeur.addExtension(Extension.subjectKeyIdentifier, false, utilitaires.createSubjectKeyIdentifier(cle));
        if (emetteur != null) {
            constructeur.addExtension(Extension.authorityKeyIdentifier, false, utilitaires.createAuthorityKeyIdentifier(emetteur));
            constructeur.addExtension(Extension.cRLDistributionPoints, false, pointDeDistribution(nomFichierEmetteur));
        }
        extensionsDuRole(constructeur, role, nomFichierEmetteur);
        PublicKey cleDeLEmetteur = emetteur == null ? cle : emetteur.getPublicKey();
        String algorithme = algorithmePour(cleDeLEmetteur);
        return new JcaX509CertificateConverter().getCertificate(
                constructeur.build(new JcaContentSignerBuilder(algorithme).setProvider(signataire).build(cleEmetteur)));
    }

    /** SHA-384 pour une clé P-384 (racine), SHA-256 sinon : condensé de force égale à la courbe. */
    static String algorithmePour(PublicKey cle) {
        int taille = ((java.security.interfaces.ECPublicKey) cle).getParams().getCurve().getField().getFieldSize();
        return taille >= 384 ? "SHA384withECDSA" : "SHA256withECDSA";
    }

    private void extensionsDuRole(X509v3CertificateBuilder c, Role role, String emetteur) throws Exception {
        switch (role) {
            case RACINE -> {
                c.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
                c.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
            }
            case AC_EMETTRICE -> {
                c.addExtension(Extension.basicConstraints, true, new BasicConstraints(0));
                c.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
                c.addExtension(Extension.authorityInfoAccess, false, acces(emetteur, false));
                c.addExtension(Extension.certificatePolicies, false, politique(POLITIQUE_ICP));
            }
            case TSA -> {
                c.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature));
                c.addExtension(Extension.extendedKeyUsage, true, new ExtendedKeyUsage(KeyPurposeId.id_kp_timeStamping));
                c.addExtension(Extension.authorityInfoAccess, false, acces(emetteur, true));
                c.addExtension(Extension.certificatePolicies, false, politique(POLITIQUE_TSA));
            }
            case OCSP -> {
                c.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature));
                c.addExtension(Extension.extendedKeyUsage, false, new ExtendedKeyUsage(KeyPurposeId.id_kp_OCSPSigning));
                c.addExtension(OCSPObjectIdentifiers.id_pkix_ocsp_nocheck, false, DERNull.INSTANCE);
            }
            case CACHET -> {
                c.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature | KeyUsage.nonRepudiation));
                c.addExtension(Extension.authorityInfoAccess, false, acces(emetteur, true));
                c.addExtension(Extension.certificatePolicies, false, politique(POLITIQUE_ICP));
            }
        }
    }

    private CRLDistPoint pointDeDistribution(String emetteur) {
        GeneralNames url = new GeneralNames(new GeneralName(GeneralName.uniformResourceIdentifier, base + "/crl/" + emetteur + ".crl"));
        return new CRLDistPoint(new DistributionPoint[] { new DistributionPoint(new DistributionPointName(url), null, null) });
    }

    private AuthorityInformationAccess acces(String emetteur, boolean avecOcsp) {
        AccessDescription ac = new AccessDescription(AccessDescription.id_ad_caIssuers,
                new GeneralName(GeneralName.uniformResourceIdentifier, base + "/ac/" + emetteur + ".cer"));
        if (!avecOcsp) {
            return new AuthorityInformationAccess(ac);
        }
        AccessDescription ocsp = new AccessDescription(AccessDescription.id_ad_ocsp,
                new GeneralName(GeneralName.uniformResourceIdentifier, base + "/ocsp"));
        return new AuthorityInformationAccess(new AccessDescription[] { ocsp, ac });
    }

    private static CertificatePolicies politique(ASN1ObjectIdentifier oid) {
        return new CertificatePolicies(new PolicyInformation(oid));
    }
}
