package ca.vinaitsolution.vinasign.confiance.infrastructure.pkcs11;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.Signature;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.DefaultSignatureAlgorithmIdentifierFinder;

/**
 * Signataire ECDSA P-256 pour Bouncy Castle dont seule la signature de l'empreinte se fait dans le module : le condensé
 * SHA-256 est calculé en mémoire. Le mécanisme combiné (CKM_ECDSA_SHA256) n'est pas fiable sur tous les modules —
 * SoftHSM2 répond CKR_OPERATION_NOT_INITIALIZED par SunPKCS11 —, même choix que le cachet de la plateforme (VS-152) et
 * les services de confiance. Un signataire par signature : il accumule les octets à signer.
 */
final class SignataireEcDuModule implements ContentSigner {

    private final Provider module;
    private final PrivateKey cle;
    private final ByteArrayOutputStream contenu = new ByteArrayOutputStream();

    SignataireEcDuModule(Provider module, PrivateKey cle) {
        this.module = module;
        this.cle = cle;
    }

    @Override
    public AlgorithmIdentifier getAlgorithmIdentifier() {
        return new DefaultSignatureAlgorithmIdentifierFinder().find("SHA256withECDSA");
    }

    @Override
    public OutputStream getOutputStream() {
        return contenu;
    }

    @Override
    public byte[] getSignature() {
        try {
            Signature signature = Signature.getInstance("NONEwithECDSA", module);
            signature.initSign(cle);
            signature.update(MessageDigest.getInstance("SHA-256").digest(contenu.toByteArray()));
            return signature.sign();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Signature par le module PKCS#11 impossible.", e);
        }
    }
}
