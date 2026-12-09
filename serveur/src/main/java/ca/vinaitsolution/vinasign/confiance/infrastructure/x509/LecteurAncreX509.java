package ca.vinaitsolution.vinasign.confiance.infrastructure.x509;

import ca.vinaitsolution.vinasign.confiance.application.port.LecteurAncre;
import ca.vinaitsolution.vinasign.confiance.domain.AncreDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.EmpreinteAncre;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationRefusee.CertificatNonAncre;
import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/**
 * Certificat soumis en PEM ou en DER (la fabrique X.509 du JDK lit les deux). Une ancre est le certificat d'une AC :
 * basicConstraints CA et, si keyUsage est présent, keyCertSign (RFC 5280 § 4.2.1.9).
 */
@Component
class LecteurAncreX509 implements LecteurAncre {

    private static final int SIGNATURE_CERTIFICAT = 5;

    @Override
    public AncreDeConfiance lire(byte[] certificat) {
        X509Certificate x509 = decoder(certificat);
        boolean[] usages = x509.getKeyUsage();
        if (x509.getBasicConstraints() < 0 || usages != null && !usages[SIGNATURE_CERTIFICAT]) {
            throw new CertificatNonAncre("ce n'est pas le certificat d'une autorité de certification");
        }
        byte[] der = encoder(x509);
        return new AncreDeConfiance(new EmpreinteAncre(HexFormat.of().formatHex(sha256(der))),
                x509.getSubjectX500Principal().getName(), x509.getNotAfter().toInstant(), der);
    }

    private static X509Certificate decoder(byte[] certificat) {
        try {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(certificat));
        } catch (CertificateException | RuntimeException e) {
            throw new CertificatNonAncre("certificat X.509 illisible");
        }
    }

    static byte[] encoder(X509Certificate certificat) {
        try {
            return certificat.getEncoded();
        } catch (CertificateException e) {
            throw new CertificatNonAncre("certificat X.509 impossible à réencoder");
        }
    }

    /** SHA-256 est exigé de toute JVM conforme ; son absence est une erreur d'environnement, pas un cas métier. */
    static byte[] sha256(byte[] der) {
        return condenseur("SHA-256").digest(der);
    }

    static MessageDigest condenseur(String algorithme) {
        try {
            return MessageDigest.getInstance(algorithme);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(algorithme + " indisponible", e);
        }
    }
}
