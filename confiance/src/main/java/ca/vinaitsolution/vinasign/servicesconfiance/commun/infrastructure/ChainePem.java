package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.List;

/** Chaîne de certificats en PEM, dans l'ordre du fichier : certificat de l'entité, puis ses AC. */
public final class ChainePem {

    private ChainePem() {
    }

    /** Le refus ne cite que le nom du fichier : le chemin complet révélerait l'arborescence du serveur. */
    public static List<X509Certificate> lire(Path pem) {
        try (InputStream flux = Files.newInputStream(pem)) {
            return CertificateFactory.getInstance("X.509").generateCertificates(flux).stream()
                    .map(X509Certificate.class::cast).toList();
        } catch (IOException | CertificateException e) {
            throw new IllegalStateException("Chaîne PEM illisible : " + pem.getFileName(), e);
        }
    }
}
