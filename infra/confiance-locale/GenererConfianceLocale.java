import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.StringWriter;
import java.security.MessageDigest;
import java.security.Signature;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Security;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.ocsp.OCSPObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers;

/**
 * Matériel de DÉVELOPPEMENT des services de confiance sur un poste (infra/demarrer-confiance.sh) : jamais en exploitation.
 * Écrit dans le dossier d'état (ignoré par git) :
 * <ul>
 *   <li>lien mTLS : AC des clients, certificat du connecteur interne (localhost), certificat client de la plateforme ;</li>
 *   <li>une racine de développement logicielle, publiée comme AC hors ligne ;</li>
 *   <li>dans le jeton SoftHSM2 (clés non extractibles) : l'unité d'horodatage, l'AC en ligne « signatures » et son
 *       délégué OCSP, chacune avec sa chaîne.</li>
 * </ul>
 * Usage : java -cp &lt;bouncycastle&gt; GenererConfianceLocale.java &lt;dossier&gt; &lt;config SunPKCS11&gt; &lt;fichier PIN&gt; &lt;CN client&gt;
 */
public final class GenererConfianceLocale {

    private static final SecureRandom HASARD = new SecureRandom();
    private static final String O = ",O=Vina IT Solution (DEVELOPPEMENT LOCAL),C=CA";

    private record Identite(X509Certificate certificat, PrivateKey cle) {}

    private GenererConfianceLocale() {
    }

    public static void main(String[] args) throws Exception {
        Path dossier = Path.of(args[0]);
        Provider module = Security.getProvider("SunPKCS11").configure(args[1]);
        char[] pin = Files.readString(Path.of(args[2])).trim().toCharArray();
        String client = args[3];
        KeyStore jeton = KeyStore.getInstance("PKCS11", module);
        jeton.load(null, pin);

        Identite acMtls = racine("CN=AC mTLS locale" + O, logiciel());
        KeyPair serveur = logiciel();
        ecrire(dossier.resolve("ac-mtls.pem"), acMtls.certificat());
        ecrire(dossier.resolve("serveur.pem"), feuilleTls("CN=localhost" + O, serveur.getPublic(), acMtls, true));
        ecrire(dossier.resolve("serveur-cle.pem"), new JcaPKCS8Generator(serveur.getPrivate(), null));
        KeyPair plateforme = logiciel();
        ecrire(dossier.resolve("client.pem"), feuilleTls("CN=" + client + O, plateforme.getPublic(), acMtls, false));
        ecrire(dossier.resolve("client-cle.pem"), new JcaPKCS8Generator(plateforme.getPrivate(), null));

        Identite racine = racine("CN=AC racine Vina DEVELOPPEMENT" + O, logiciel());
        ecrire(dossier.resolve("racine.pem"), racine.certificat());

        KeyPair tsa = materiel(module);
        X509Certificate certTsa = tsa(tsa.getPublic(), racine);
        jeton.setKeyEntry("tsa-locale", tsa.getPrivate(), null, new Certificate[] { certTsa, racine.certificat() });
        ecrire(dossier.resolve("tsa-chaine.pem"), certTsa, racine.certificat());

        KeyPair ac = materiel(module);
        X509Certificate certAc = acEmettrice(ac.getPublic(), racine);
        jeton.setKeyEntry("ac-signatures-locale", ac.getPrivate(), null, new Certificate[] { certAc, racine.certificat() });
        ecrire(dossier.resolve("ac-signatures.pem"), certAc, racine.certificat());

        KeyPair ocsp = materiel(module);
        X509Certificate certOcsp = delegueOcsp(ocsp.getPublic(), new Identite(certAc, ac.getPrivate()), module);
        jeton.setKeyEntry("ocsp-signatures-locale", ocsp.getPrivate(), null, new Certificate[] { certOcsp, certAc });
        ecrire(dossier.resolve("ocsp-signatures.pem"), certOcsp, certAc);
        System.out.println("matériel de développement écrit dans " + dossier);
    }

    private static KeyPair logiciel() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }

    private static KeyPair materiel(Provider module) throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC", module);
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }

    private static JcaX509v3CertificateBuilder constructeur(X509Certificate emetteur, String sujet, PublicKey cle, Duration validite)
            throws Exception {
        Instant debut = Instant.now().minus(Duration.ofMinutes(5));
        var c = emetteur == null
                ? new JcaX509v3CertificateBuilder(new X500Name(sujet), serie(), Date.from(debut), Date.from(debut.plus(validite)), new X500Name(sujet), cle)
                : new JcaX509v3CertificateBuilder(emetteur, serie(), Date.from(debut), Date.from(debut.plus(validite)), new X500Name(sujet), cle);
        JcaX509ExtensionUtils outils = new JcaX509ExtensionUtils();
        c.addExtension(Extension.subjectKeyIdentifier, false, outils.createSubjectKeyIdentifier(cle));
        if (emetteur != null) {
            c.addExtension(Extension.authorityKeyIdentifier, false, outils.createAuthorityKeyIdentifier(emetteur));
        }
        return c;
    }

    private static Identite racine(String sujet, KeyPair cles) throws Exception {
        var c = constructeur(null, sujet, cles.getPublic(), Duration.ofDays(7300));
        c.addExtension(Extension.basicConstraints, true, new BasicConstraints(1));
        c.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
        return new Identite(signer(c, cles.getPrivate(), null), cles.getPrivate());
    }

    private static X509Certificate feuilleTls(String sujet, PublicKey cle, Identite ac, boolean serveur) throws Exception {
        var c = constructeur(ac.certificat(), sujet, cle, Duration.ofDays(825));
        c.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature));
        c.addExtension(Extension.extendedKeyUsage, false, new ExtendedKeyUsage(serveur ? KeyPurposeId.id_kp_serverAuth : KeyPurposeId.id_kp_clientAuth));
        if (serveur) {
            c.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(new GeneralName[] {
                    new GeneralName(GeneralName.dNSName, "localhost"), new GeneralName(GeneralName.iPAddress, "127.0.0.1") }));
        }
        return signer(c, ac.cle(), null);
    }

    private static X509Certificate tsa(PublicKey cle, Identite racine) throws Exception {
        var c = constructeur(racine.certificat(), "CN=VinaSign Time DEVELOPPEMENT" + O, cle, Duration.ofDays(1095));
        c.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature));
        c.addExtension(Extension.extendedKeyUsage, true, new ExtendedKeyUsage(KeyPurposeId.id_kp_timeStamping));
        return signer(c, racine.cle(), null);
    }

    private static X509Certificate acEmettrice(PublicKey cle, Identite racine) throws Exception {
        var c = constructeur(racine.certificat(), "CN=AC Signatures Vina DEVELOPPEMENT" + O, cle, Duration.ofDays(3650));
        c.addExtension(Extension.basicConstraints, true, new BasicConstraints(0));
        c.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
        return signer(c, racine.cle(), null);
    }

    private static X509Certificate delegueOcsp(PublicKey cle, Identite ac, Provider module) throws Exception {
        var c = constructeur(ac.certificat(), "CN=OCSP Signatures DEVELOPPEMENT" + O, cle, Duration.ofDays(90));
        c.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.digitalSignature));
        c.addExtension(Extension.extendedKeyUsage, false, new ExtendedKeyUsage(KeyPurposeId.id_kp_OCSPSigning));
        c.addExtension(OCSPObjectIdentifiers.id_pkix_ocsp_nocheck, false, DERNull.INSTANCE);
        return signer(c, ac.cle(), module);
    }

    private static BigInteger serie() {
        return new BigInteger(127, HASARD).add(BigInteger.ONE);
    }

    private static X509Certificate signer(JcaX509v3CertificateBuilder c, PrivateKey cle, Provider module) throws Exception {
        ContentSigner signataire = module == null ? new JcaContentSignerBuilder("SHA256withECDSA").build(cle) : signataireModule(cle, module);
        return new JcaX509CertificateConverter().getCertificate(c.build(signataire));
    }

    /** SoftHSM2 ne signe pas en plusieurs parties avec ECDSA-SHA256 : condensat calculé ici, signature brute dans le module. */
    private static ContentSigner signataireModule(PrivateKey cle, Provider module) {
        ByteArrayOutputStream tampon = new ByteArrayOutputStream();
        return new ContentSigner() {
            @Override
            public AlgorithmIdentifier getAlgorithmIdentifier() {
                return new AlgorithmIdentifier(X9ObjectIdentifiers.ecdsa_with_SHA256);
            }

            @Override
            public OutputStream getOutputStream() {
                return tampon;
            }

            @Override
            public byte[] getSignature() {
                try {
                    Signature s = Signature.getInstance("NONEwithECDSA", module);
                    s.initSign(cle);
                    s.update(MessageDigest.getInstance("SHA-256").digest(tampon.toByteArray()));
                    return s.sign();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }

    private static void ecrire(Path fichier, Object... objets) throws Exception {
        StringWriter texte = new StringWriter();
        try (JcaPEMWriter ecrivain = new JcaPEMWriter(texte)) {
            for (Object o : objets) {
                ecrivain.writeObject(o);
            }
        }
        Files.writeString(fichier, texte.toString());
    }
}
