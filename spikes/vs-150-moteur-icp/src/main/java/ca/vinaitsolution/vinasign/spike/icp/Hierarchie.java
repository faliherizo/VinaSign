package ca.vinaitsolution.vinasign.spike.icp;

import java.io.StringWriter;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.CRLNumber;
import org.bouncycastle.asn1.x509.CRLReason;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.cert.X509v2CRLBuilder;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import ca.vinaitsolution.vinasign.spike.icp.Profils.Role;

/**
 * Hiérarchie d'essai : racine (P-384), AC « Signatures » et AC « Infrastructure » (P-256), TSA, deux délégués OCSP,
 * un cachet et un certificat révoqué. Toutes les clés d'autorité sont générées dans le HSM. Seule la clé du cachet est
 * logicielle : pyHanko doit la lire pour signer le PDF d'essai, ce qui est l'objet du test et non un modèle.
 */
final class Hierarchie {

    record Emis(X509Certificate certificat, PrivateKey cle) {}

    final Map<String, Emis> emis = new LinkedHashMap<>();
    final Map<String, byte[]> crl = new LinkedHashMap<>();
    final Set<BigInteger> revoques;
    final Hsm hsm;

    Hierarchie(Hsm hsm, Profils profils) throws Exception {
        this.hsm = hsm;
        var p11 = hsm.fournisseur();
        KeyPair racine = hsm.paireEc("secp384r1");
        emis.put("racine", new Emis(profils.emettre(Role.RACINE, "Racine VinaSign ESSAI", null, racine.getPublic(),
                null, racine.getPrivate(), p11, Duration.ofDays(365 * 20)), racine.getPrivate()));
        autorite(profils, "ac-signatures", "AC Signatures ESSAI", Role.AC_EMETTRICE, "racine", Duration.ofDays(365 * 10));
        autorite(profils, "ac-infrastructure", "AC Infrastructure ESSAI", Role.AC_EMETTRICE, "racine", Duration.ofDays(365 * 10));
        autorite(profils, "tsa", "VinaSign Time ESSAI", Role.TSA, "ac-infrastructure", Duration.ofDays(365 * 6));
        autorite(profils, "ocsp-infrastructure", "OCSP AC Infrastructure ESSAI", Role.OCSP, "ac-infrastructure", Duration.ofDays(30));
        autorite(profils, "ocsp-signatures", "OCSP AC Signatures ESSAI", Role.OCSP, "ac-signatures", Duration.ofDays(30));
        autorite(profils, "revoque", "Certificat revoque ESSAI", Role.CACHET, "ac-signatures", Duration.ofDays(365));

        KeyPairGenerator logiciel = KeyPairGenerator.getInstance("EC");
        logiciel.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair cachet = logiciel.generateKeyPair();
        Emis signatures = emis.get("ac-signatures");
        emis.put("cachet", new Emis(profils.emettre(Role.CACHET, "Clinique Riviere-Claire ESSAI", "ac-signatures",
                cachet.getPublic(), signatures.certificat(), signatures.cle(), p11, Duration.ofDays(365 * 3)), cachet.getPrivate()));

        revoques = Set.of(emis.get("revoque").certificat().getSerialNumber());
        crl.put("racine", crl("racine", Set.of()));
        crl.put("ac-signatures", crl("ac-signatures", revoques));
        crl.put("ac-infrastructure", crl("ac-infrastructure", Set.of()));
    }

    private void autorite(Profils profils, String cle, String nom, Role role, String emetteur, Duration validite) throws Exception {
        KeyPair paire = hsm.paireEc("secp256r1");
        Emis parent = emis.get(emetteur);
        emis.put(cle, new Emis(profils.emettre(role, nom, emetteur, paire.getPublic(), parent.certificat(), parent.cle(),
                hsm.fournisseur(), validite), paire.getPrivate()));
    }

    private byte[] crl(String autorite, Set<BigInteger> revoques) throws Exception {
        Emis ac = emis.get(autorite);
        Instant maintenant = Instant.now();
        X509v2CRLBuilder constructeur = new X509v2CRLBuilder(
                X500Name.getInstance(ac.certificat().getSubjectX500Principal().getEncoded()), Date.from(maintenant));
        constructeur.setNextUpdate(Date.from(maintenant.plus(Duration.ofHours(6))));
        for (BigInteger numero : revoques) {
            constructeur.addCRLEntry(numero, Date.from(maintenant), CRLReason.keyCompromise);
        }
        constructeur.addExtension(Extension.authorityKeyIdentifier, false,
                new JcaX509ExtensionUtils().createAuthorityKeyIdentifier(ac.certificat()));
        constructeur.addExtension(Extension.cRLNumber, false, new CRLNumber(BigInteger.ONE));
        String algorithme = Profils.algorithmePour(ac.certificat().getPublicKey());
        return constructeur.build(new JcaContentSignerBuilder(algorithme).setProvider(hsm.fournisseur()).build(ac.cle()))
                .getEncoded();
    }

    /** Écrit certificats, CRL et la clé logicielle du cachet ; vérifie qu'aucune clé du HSM n'est exportable. */
    void ecrire(Path dossier) throws Exception {
        Files.createDirectories(dossier);
        StringBuilder extraction = new StringBuilder();
        for (var entree : emis.entrySet()) {
            Files.writeString(dossier.resolve(entree.getKey() + ".pem"), pem(entree.getValue().certificat()));
            PrivateKey cle = entree.getValue().cle();
            if (!entree.getKey().equals("cachet")) {
                extraction.append(entree.getKey()).append(" : fournisseur=").append(cle.getClass().getSimpleName())
                        .append(", getEncoded()=").append(cle.getEncoded() == null ? "null (non exportable)" : "EXPORTABLE")
                        .append('\n');
            }
        }
        Files.writeString(dossier.resolve("cachet-cle.pem"), pem(new JcaPKCS8Generator(emis.get("cachet").cle(), null)));
        Files.writeString(dossier.resolve("extraction.txt"), extraction);
        for (var entree : crl.entrySet()) {
            Files.write(dossier.resolve(entree.getKey() + ".crl"), entree.getValue());
        }
    }

    static String pem(Object objet) throws Exception {
        StringWriter texte = new StringWriter();
        try (JcaPEMWriter ecrivain = new JcaPEMWriter(texte)) {
            ecrivain.writeObject(objet);
        }
        return texte.toString();
    }
}
