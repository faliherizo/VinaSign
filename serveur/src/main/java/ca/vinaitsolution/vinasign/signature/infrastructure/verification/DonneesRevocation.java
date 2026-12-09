package ca.vinaitsolution.vinasign.signature.infrastructure.verification;

import ca.vinaitsolution.vinasign.signature.domain.validation.ConstatsSignature.Statut;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.cert.CertificateFactory;
import java.security.cert.X509CRL;
import java.security.cert.X509CRLEntry;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.cert.ocsp.BasicOCSPResp;
import org.bouncycastle.cert.ocsp.OCSPResp;
import org.bouncycastle.cert.ocsp.RevokedStatus;
import org.bouncycastle.cert.ocsp.SingleResp;
import org.bouncycastle.cert.ocsp.UnknownStatus;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

/**
 * Données de validation portées par le document (dictionnaire DSS, ETSI EN 319 142-1 § 5.4.2) : certificats, CRL et
 * réponses OCSP. La vérification est publique : elle ne lit que ces données et n'ouvre <strong>jamais</strong> de
 * connexion (aucune requête vers une adresse tirée du document). Une CRL ou une réponse OCSP n'est retenue que si sa
 * signature se vérifie avec la clé de l'émetteur du certificat, ou d'un délégué OCSP que cet émetteur a certifié. Une
 * réponse OCSP « inconnu » n'apporte aucun statut.
 */
final class DonneesRevocation {

    private static final String OCSP_SIGNATURE = KeyPurposeId.id_kp_OCSPSigning.getId();

    private final List<X509Certificate> certificats;
    private final List<X509CRL> listes;
    private final List<BasicOCSPResp> reponses;

    DonneesRevocation(List<X509Certificate> certificats, List<X509CRL> listes, List<BasicOCSPResp> reponses) {
        this.certificats = List.copyOf(certificats);
        this.listes = List.copyOf(listes);
        this.reponses = List.copyOf(reponses);
    }

    /** Lecture du DSS ; une entrée illisible est ignorée, comme si elle était absente. */
    static DonneesRevocation de(PDDocument doc) {
        COSDictionary dss = doc.getDocumentCatalog().getCOSObject().getCOSDictionary(COSName.getPDFName("DSS"));
        if (dss == null) {
            return new DonneesRevocation(List.of(), List.of(), List.of());
        }
        List<X509Certificate> certificats = new ArrayList<>();
        List<X509CRL> listes = new ArrayList<>();
        List<BasicOCSPResp> reponses = new ArrayList<>();
        for (byte[] c : flux(dss, "Certs")) {
            lire(() -> (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(c))).ifPresent(certificats::add);
        }
        for (byte[] l : flux(dss, "CRLs")) {
            lire(() -> (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(new ByteArrayInputStream(l))).ifPresent(listes::add);
        }
        for (byte[] o : flux(dss, "OCSPs")) {
            lire(() -> (BasicOCSPResp) new OCSPResp(o).getResponseObject()).ifPresent(reponses::add);
        }
        return new DonneesRevocation(certificats, listes, reponses);
    }

    private static List<byte[]> flux(COSDictionary dss, String cle) {
        List<byte[]> sortie = new ArrayList<>();
        if (dss.getDictionaryObject(COSName.getPDFName(cle)) instanceof COSArray tableau) {
            for (COSBase element : tableau) {
                Object objet = element instanceof org.apache.pdfbox.cos.COSObject o ? o.getObject() : element;
                if (objet instanceof COSStream s) {
                    lire(() -> {
                        try (InputStream in = s.createInputStream()) {
                            return in.readAllBytes();
                        }
                    }).ifPresent(sortie::add);
                }
            }
        }
        return sortie;
    }

    private static <T> Optional<T> lire(VerificateurPades.Verification<T> lecture) {
        return Optional.ofNullable(VerificateurPades.essayer(lecture, null));
    }

    /** Certificats du DSS, à joindre à ceux de la signature pour bâtir le chemin. */
    List<X509Certificate> certificats() {
        return certificats;
    }

    /** Émetteur du certificat parmi ceux connus : même nom, et sa clé vérifie la signature du certificat. */
    Optional<X509Certificate> emetteur(X509Certificate c, Collection<X509Certificate> connus) {
        return Stream.concat(connus.stream(), certificats.stream())
                .filter(e -> e.getSubjectX500Principal().equals(c.getIssuerX500Principal()))
                .filter(e -> VerificateurPades.essayer(() -> {
                    c.verify(e.getPublicKey());
                    return true;
                }, false)).findFirst();
    }

    /**
     * Statut du certificat d'après les CRL et réponses OCSP de son émetteur. Connu dès qu'une donnée de l'émetteur se
     * vérifie ; révoqué à la plus ancienne date de révocation trouvée.
     */
    Statut statut(X509Certificate c, Collection<X509Certificate> connus) {
        Optional<X509Certificate> emetteur = emetteur(c, connus);
        if (emetteur.isEmpty()) {
            return Statut.inconnu();
        }
        List<X509CRL> crl = listes.stream().filter(l -> signeePar(l, emetteur.get())).toList();
        List<SingleResp> ocsp = reponses.stream().filter(r -> signeePourEmetteur(r, emetteur.get()))
                .flatMap(r -> Stream.of(r.getResponses())).filter(s -> designe(s, c, emetteur.get()))
                .filter(s -> !(s.getCertStatus() instanceof UnknownStatus)).toList();
        if (crl.isEmpty() && ocsp.isEmpty()) {
            return Statut.inconnu();
        }
        Stream<Instant> parCrl = crl.stream().map(l -> l.getRevokedCertificate(c)).filter(e -> e != null)
                .map(X509CRLEntry::getRevocationDate).map(java.util.Date::toInstant);
        Stream<Instant> parOcsp = ocsp.stream().filter(s -> s.getCertStatus() instanceof RevokedStatus)
                .map(s -> ((RevokedStatus) s.getCertStatus()).getRevocationTime().toInstant());
        return Stream.concat(parCrl, parOcsp).min(Instant::compareTo).map(Statut::revoque).orElseGet(Statut::bon);
    }

    private static boolean signeePar(X509CRL l, X509Certificate emetteur) {
        return l.getIssuerX500Principal().equals(emetteur.getSubjectX500Principal()) && VerificateurPades.essayer(() -> {
            l.verify(emetteur.getPublicKey());
            return true;
        }, false);
    }

    /** Signée par l'émetteur lui-même, ou par un délégué qu'il a certifié pour signer des réponses OCSP (RFC 6960 § 4.2.2.2). */
    private static boolean signeePourEmetteur(BasicOCSPResp r, X509Certificate emetteur) {
        if (signatureOcspValide(r, emetteur)) {
            return true;
        }
        return Stream.of(r.getCerts()).map(DonneesRevocation::convertir).flatMap(Optional::stream)
                .filter(d -> VerificateurPades.essayer(() -> {
                    d.verify(emetteur.getPublicKey());
                    return d.getExtendedKeyUsage() != null && d.getExtendedKeyUsage().contains(OCSP_SIGNATURE);
                }, false)).anyMatch(d -> signatureOcspValide(r, d));
    }

    private static boolean signatureOcspValide(BasicOCSPResp r, X509Certificate signataire) {
        return VerificateurPades.essayer(() -> r.isSignatureValid(new JcaContentVerifierProviderBuilder().build(signataire.getPublicKey())), false);
    }

    private static boolean designe(SingleResp s, X509Certificate c, X509Certificate emetteur) {
        return s.getCertID().getSerialNumber().equals(c.getSerialNumber()) && VerificateurPades.essayer(() ->
                s.getCertID().matchesIssuer(new JcaX509CertificateHolder(emetteur), new JcaDigestCalculatorProviderBuilder().build()), false);
    }

    private static Optional<X509Certificate> convertir(X509CertificateHolder h) {
        return lire(() -> new JcaX509CertificateConverter().getCertificate(h));
    }
}
