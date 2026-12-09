package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import java.nio.file.Path;
import java.security.cert.CertificateEncodingException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.CertificatsDesAc;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatAc;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;

/** Certificats d'AC lus au démarrage depuis leurs fichiers PEM : un fichier absent, vide ou illisible l'empêche. */
public final class CertificatsAcConfigures implements CertificatsDesAc {

    private final List<CertificatAc> certificats;

    public CertificatsAcConfigures(Map<String, Path> fichiers) throws CertificateEncodingException {
        List<CertificatAc> lus = new ArrayList<>();
        for (Map.Entry<String, Path> fichier : fichiers.entrySet()) {
            List<X509Certificate> chaine = ChainePem.lire(fichier.getValue());
            if (chaine.isEmpty()) {
                throw new IllegalStateException("Aucun certificat pour l'AC publiée « " + fichier.getKey() + " ».");
            }
            X509Certificate certificat = chaine.get(0);
            lus.add(new CertificatAc(fichier.getKey(), certificat.getEncoded(), certificat.getSubjectX500Principal().getName(),
                    certificat.getNotAfter().toInstant()));
        }
        this.certificats = List.copyOf(lus);
    }

    @Override
    public List<CertificatAc> publies() {
        return certificats;
    }
}
