package ca.vinaitsolution.vinasign.signature.infrastructure.verification;

import ca.vinaitsolution.vinasign.commun.application.port.AncresDeConfiance;
import java.io.ByteArrayInputStream;
import java.security.cert.CertPathBuilder;
import java.security.cert.CertStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.CollectionCertStoreParameters;
import java.security.cert.PKIXBuilderParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509CertSelector;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;

/**
 * Un certificat est rattaché à la liste s'il est une ancre de la liste de confiance VinaSign, ou si un chemin PKIX le relie à
 * l'une d'elles par les certificats joints à la signature (VS-190). Jamais le magasin de la JVM. La révocation est
 * établie à part, sur les données du document (DonneesRevocation, VS-192) : ici, seulement l'appartenance du chemin à
 * la liste, à la date donnée.
 */
final class CheminVersAncre {

    private final AncresDeConfiance ancres;

    CheminVersAncre(AncresDeConfiance ancres) {
        this.ancres = ancres;
    }

    boolean rattache(X509CertificateHolder certificat, Collection<X509CertificateHolder> joints, Instant date) {
        return VerificateurPades.essayer(() -> {
            List<byte[]> derAncres = ancres.courantes();
            byte[] cible = certificat.getEncoded();
            if (derAncres.stream().anyMatch(a -> Arrays.equals(a, cible))) {
                return true;
            }
            CertificateFactory fabrique = CertificateFactory.getInstance("X.509");
            Set<TrustAnchor> confiance = new HashSet<>();
            for (byte[] ancre : derAncres) {
                confiance.add(new TrustAnchor((X509Certificate) fabrique.generateCertificate(new ByteArrayInputStream(ancre)), null));
            }
            X509CertSelector selection = new X509CertSelector();
            selection.setCertificate(convertir(certificat));
            PKIXBuilderParameters parametres = new PKIXBuilderParameters(confiance, selection);
            parametres.setRevocationEnabled(false);
            parametres.setDate(Date.from(date));
            List<X509Certificate> intermediaires = new ArrayList<>();
            for (X509CertificateHolder joint : joints) {
                intermediaires.add(convertir(joint));
            }
            parametres.addCertStore(CertStore.getInstance("Collection", new CollectionCertStoreParameters(intermediaires)));
            CertPathBuilder.getInstance("PKIX").build(parametres);
            return true;
        }, false);
    }

    private static X509Certificate convertir(X509CertificateHolder holder) throws CertificateException {
        return new JcaX509CertificateConverter().getCertificate(holder);
    }
}
