package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.Signature;
import java.util.Map;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.DigestInfo;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.DefaultSignatureAlgorithmIdentifierFinder;

/**
 * Signataire de contenu pour Bouncy Castle : le condensé (SHA-2) est calculé en mémoire, seule la signature de
 * l'empreinte se fait dans le module (NONEwithECDSA, ou NONEwithRSA sur un DigestInfo). Les mécanismes combinés
 * (CKM_ECDSA_SHA256) ne sont pas fiables sur tous les modules : SoftHSM2 répond CKR_OPERATION_NOT_INITIALIZED par
 * SunPKCS11. Même choix que la plateforme (VS-152). Un signataire par signature : il accumule les octets à signer.
 *
 * <p>Le service de signature du module est obtenu dès la construction : un module hors service est détecté avant que
 * Bouncy Castle ne construise la structure signée. Le condensé est un paramètre : SHA-384 pour une clé P-384 (racine),
 * SHA-256 sinon (VS-170, algorithmes interchangeables).
 */
public final class SignataireDuModule implements ContentSigner {

    private static final Map<String, ASN1ObjectIdentifier> CONDENSES = Map.of(
            "SHA-256", NISTObjectIdentifiers.id_sha256, "SHA-384", NISTObjectIdentifiers.id_sha384,
            "SHA-512", NISTObjectIdentifiers.id_sha512);

    private final ClePkcs11 cle;
    private final String condensat;
    private final boolean ec;
    private final Signature signature;
    private final ByteArrayOutputStream contenu = new ByteArrayOutputStream();

    public SignataireDuModule(ClePkcs11 cle, String condensat) throws NoSuchAlgorithmException {
        if (!CONDENSES.containsKey(condensat)) {
            throw new IllegalArgumentException("Condensé de signature : SHA-256, SHA-384 ou SHA-512.");
        }
        this.cle = cle;
        this.condensat = condensat;
        this.ec = estEc(cle);
        this.signature = Signature.getInstance(ec ? "NONEwithECDSA" : "NONEwithRSA", cle.module());
    }

    public SignataireDuModule(ClePkcs11 cle) throws NoSuchAlgorithmException {
        this(cle, "SHA-256");
    }

    private static boolean estEc(ClePkcs11 cle) {
        return "EC".equals(cle.cle().getAlgorithm());
    }

    /** Algorithme équivalent pour une vérification ordinaire (JCA ou outil tiers), ex. SHA384withECDSA. */
    public static String algorithmeJca(ClePkcs11 cle, String condensat) {
        return condensat.replace("-", "") + (estEc(cle) ? "withECDSA" : "withRSA");
    }

    public static String algorithmeJca(ClePkcs11 cle) {
        return algorithmeJca(cle, "SHA-256");
    }

    @Override
    public AlgorithmIdentifier getAlgorithmIdentifier() {
        return new DefaultSignatureAlgorithmIdentifierFinder().find(algorithmeJca(cle, condensat));
    }

    @Override
    public OutputStream getOutputStream() {
        return contenu;
    }

    @Override
    public byte[] getSignature() {
        try {
            byte[] empreinte = MessageDigest.getInstance(condensat).digest(contenu.toByteArray());
            signature.initSign(cle.cle());
            signature.update(ec ? empreinte : digestInfo(condensat, empreinte));
            return signature.sign();
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("Signature par le module PKCS#11 impossible.", e);
        }
    }

    static byte[] digestInfo(String condensat, byte[] empreinte) throws IOException {
        return new DigestInfo(new AlgorithmIdentifier(CONDENSES.get(condensat), DERNull.INSTANCE), empreinte).getEncoded();
    }
}
