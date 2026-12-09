package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.AutoriteDeCertification;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.CertificatEmis;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.ObjetDemande;
import java.io.ByteArrayInputStream;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.X509EncodedKeySpec;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;

/**
 * Adaptateur vers le contexte autorite : la demande approuvée devient une émission de {@link EmettreCertificat}, qui
 * signe dans le module, inscrit au registre (statut OCSP, CRL) et consigne {@code certificat-emis}.
 */
public final class EmissionParAutorite implements AutoriteDeCertification {

    private final EmettreCertificat emettre;

    public EmissionParAutorite(EmettreCertificat emettre) {
        this.emettre = emettre;
    }

    @Override
    public CertificatEmis emettre(ObjetDemande objet) {
        byte[] der = emettre.emettre(new EmettreCertificat.Demande(objet.autorite(), objet.profil(), objet.sujet(), cle(objet.cle())));
        return new CertificatEmis(x509(der).getSerialNumber().toString(16), der);
    }

    static PublicKey cle(byte[] spki) {
        try {
            String algorithme = SubjectPublicKeyInfo.getInstance(spki).getAlgorithm().getAlgorithm().getId();
            return KeyFactory.getInstance(algorithme).generatePublic(new X509EncodedKeySpec(spki));
        } catch (GeneralSecurityException | RuntimeException illisible) {
            throw new IllegalStateException("Clé publique de la demande inutilisable.", illisible);
        }
    }

    static X509Certificate x509(byte[] der) {
        try {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
        } catch (GeneralSecurityException illisible) {
            throw new IllegalStateException("Certificat émis illisible.", illisible);
        }
    }
}
