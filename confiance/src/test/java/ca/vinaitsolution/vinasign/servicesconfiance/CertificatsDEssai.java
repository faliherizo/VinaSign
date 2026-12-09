package ca.vinaitsolution.vinasign.servicesconfiance;

import java.io.StringWriter;
import java.math.BigInteger;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicLong;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

/**
 * Certificats d'essai du lien mTLS, générés à chaque exécution (aucune clé dans le dépôt) : une AC des clients et du
 * serveur, le certificat du serveur (localhost), un client autorisé, un client signé par la même AC mais non autorisé,
 * et un client d'une AC étrangère.
 */
public final class CertificatsDEssai {

    public static final String CLIENT_AUTORISE = "plateforme-essai";
    public static final String CLIENT_NON_AUTORISE = "intrus-essai";
    private static final AtomicLong SERIE = new AtomicLong(1);

    public record Identite(X509Certificate certificat, KeyPair cles) {}

    public final Path dossier;
    public final Identite ac;
    public final Identite serveur;
    public final Identite autorise;
    public final Identite nonAutorise;
    public final Identite etranger;

    public CertificatsDEssai() throws Exception {
        dossier = Files.createTempDirectory("confiance-tls");
        ac = autorite("AC essai");
        Identite acEtrangere = autorite("AC etrangere");
        serveur = feuille("localhost", ac, true);
        autorise = feuille(CLIENT_AUTORISE, ac, false);
        nonAutorise = feuille(CLIENT_NON_AUTORISE, ac, false);
        etranger = feuille(CLIENT_AUTORISE, acEtrangere, false);
        ecrire("ac.pem", ac.certificat());
        ecrire("serveur.pem", serveur.certificat());
        ecrire("serveur-cle.pem", new JcaPKCS8Generator(serveur.cles().getPrivate(), null));
    }

    public Path fichier(String nom) {
        return dossier.resolve(nom);
    }

    /** Client HTTP présentant l'identité donnée (ou aucune), et faisant confiance à l'AC d'essai pour le serveur. */
    public HttpClient client(Identite identite) throws Exception {
        KeyStore magasin = KeyStore.getInstance("PKCS12");
        magasin.load(null, null);
        if (identite != null) {
            magasin.setKeyEntry("client", identite.cles().getPrivate(), new char[0], new Certificate[] { identite.certificat() });
        }
        KeyManagerFactory cles = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        cles.init(magasin, new char[0]);
        KeyStore confiance = KeyStore.getInstance("PKCS12");
        confiance.load(null, null);
        confiance.setCertificateEntry("ac", ac.certificat());
        TrustManagerFactory racines = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        racines.init(confiance);
        SSLContext contexte = SSLContext.getInstance("TLS");
        contexte.init(cles.getKeyManagers(), racines.getTrustManagers(), null);
        return HttpClient.newBuilder().sslContext(contexte).connectTimeout(Duration.ofSeconds(5)).build();
    }

    /** Certificat de TSA d'essai émis par l'AC d'essai pour une clé du module ; usage timeStamping critique ou non. */
    public X509Certificate tsa(java.security.PublicKey cle, boolean usageCritique) throws Exception {
        return tsa(cle, usageCritique, Instant.now().minusSeconds(60), Instant.now().plus(Duration.ofDays(1)));
    }

    /** Certificat de TSA d'essai valide sur la période donnée (renouvellement de clé, VS-162). */
    public X509Certificate tsa(java.security.PublicKey cle, boolean usageCritique, Instant debut, Instant fin) throws Exception {
        var constructeur = new JcaX509v3CertificateBuilder(ac.certificat(), BigInteger.valueOf(SERIE.getAndIncrement()),
                Date.from(debut), Date.from(fin), new X500Name("CN=VinaSign Time ESSAI,O=Vina IT Solution (ESSAI)"), cle);
        constructeur.addExtension(Extension.keyUsage, true, new org.bouncycastle.asn1.x509.KeyUsage(
                org.bouncycastle.asn1.x509.KeyUsage.digitalSignature));
        constructeur.addExtension(Extension.extendedKeyUsage, usageCritique,
                new org.bouncycastle.asn1.x509.ExtendedKeyUsage(org.bouncycastle.asn1.x509.KeyPurposeId.id_kp_timeStamping));
        return signer(constructeur, ac.cles());
    }

    /** AC subordonnée d'essai (longueur de chemin 0) pour une clé du module : elle émet, elle n'a pas de sous-AC. */
    public X509Certificate acSubordonnee(java.security.PublicKey cle, String nom) throws Exception {
        var constructeur = new JcaX509v3CertificateBuilder(ac.certificat(), BigInteger.valueOf(SERIE.getAndIncrement()),
                Date.from(Instant.now().minusSeconds(60)), Date.from(Instant.now().plus(Duration.ofDays(1))),
                new X500Name("CN=" + nom + ",O=Vina IT Solution (ESSAI),C=CA"), cle);
        constructeur.addExtension(Extension.basicConstraints, true, new BasicConstraints(0));
        constructeur.addExtension(Extension.keyUsage, true, new org.bouncycastle.asn1.x509.KeyUsage(
                org.bouncycastle.asn1.x509.KeyUsage.keyCertSign | org.bouncycastle.asn1.x509.KeyUsage.cRLSign));
        return signer(constructeur, ac.cles());
    }

    /** Délégué OCSP logiciel émis par l'AC d'essai ; avec {@code usageOcsp} faux, sans l'usage OCSPSigning. */
    public X509Certificate delegueOcsp(java.security.PublicKey cle, boolean usageOcsp) throws Exception {
        var constructeur = new JcaX509v3CertificateBuilder(ac.certificat(), BigInteger.valueOf(SERIE.getAndIncrement()),
                Date.from(Instant.now().minusSeconds(60)), Date.from(Instant.now().plus(Duration.ofDays(1))),
                new X500Name("CN=OCSP logiciel ESSAI,O=Vina IT Solution (ESSAI)"), cle);
        constructeur.addExtension(Extension.keyUsage, true, new org.bouncycastle.asn1.x509.KeyUsage(
                org.bouncycastle.asn1.x509.KeyUsage.digitalSignature));
        if (usageOcsp) {
            constructeur.addExtension(Extension.extendedKeyUsage, false,
                    new org.bouncycastle.asn1.x509.ExtendedKeyUsage(org.bouncycastle.asn1.x509.KeyPurposeId.id_kp_OCSPSigning));
        }
        return signer(constructeur, ac.cles());
    }

    public void ecrireChaine(String nom, X509Certificate... chaine) throws Exception {
        StringBuilder pem = new StringBuilder();
        for (X509Certificate c : chaine) {
            pem.append(pem(c));
        }
        Files.writeString(dossier.resolve(nom), pem);
    }

    private static KeyPair paire() throws Exception {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("EC");
        generateur.initialize(new ECGenParameterSpec("secp256r1"));
        return generateur.generateKeyPair();
    }

    private static Identite autorite(String nom) throws Exception {
        KeyPair cles = paire();
        X500Name sujet = new X500Name("CN=" + nom);
        var constructeur = new JcaX509v3CertificateBuilder(sujet, BigInteger.valueOf(SERIE.getAndIncrement()),
                Date.from(Instant.now().minusSeconds(60)), Date.from(Instant.now().plus(Duration.ofDays(1))), sujet, cles.getPublic());
        constructeur.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
        return new Identite(signer(constructeur, cles), cles);
    }

    private static Identite feuille(String nom, Identite emetteur, boolean serveur) throws Exception {
        KeyPair cles = paire();
        var constructeur = new JcaX509v3CertificateBuilder(emetteur.certificat(), BigInteger.valueOf(SERIE.getAndIncrement()),
                Date.from(Instant.now().minusSeconds(60)), Date.from(Instant.now().plus(Duration.ofDays(1))),
                new X500Name("CN=" + nom + ",O=Vina IT Solution (ESSAI)"), cles.getPublic());
        if (serveur) {
            constructeur.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(new GeneralName[] {
                    new GeneralName(GeneralName.dNSName, "localhost"), new GeneralName(GeneralName.iPAddress, "127.0.0.1") }));
        }
        return new Identite(signer(constructeur, emetteur.cles()), cles);
    }

    private static X509Certificate signer(JcaX509v3CertificateBuilder constructeur, KeyPair emetteur) throws Exception {
        return new JcaX509CertificateConverter().getCertificate(
                constructeur.build(new JcaContentSignerBuilder("SHA256withECDSA").build(emetteur.getPrivate())));
    }

    private void ecrire(String nom, Object objet) throws Exception {
        Files.writeString(dossier.resolve(nom), pem(objet));
    }

    public static String pem(Object objet) throws Exception {
        StringWriter texte = new StringWriter();
        try (JcaPEMWriter ecrivain = new JcaPEMWriter(texte)) {
            ecrivain.writeObject(objet);
        }
        return texte.toString();
    }
}
