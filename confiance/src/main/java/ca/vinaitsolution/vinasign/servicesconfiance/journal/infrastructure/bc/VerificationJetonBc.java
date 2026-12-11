package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.bc;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.VerificationJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.ControleJeton;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Empreinte;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.MotifJeton;
import java.security.GeneralSecurityException;
import java.security.cert.CertPathBuilder;
import java.security.cert.CertStore;
import java.security.cert.CollectionCertStoreParameters;
import java.security.cert.PKIXBuilderParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509CertSelector;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.tsp.TimeStampToken;

/**
 * Vérification hors ligne d'un jeton VinaSign Time (VS-155) par Bouncy Castle et le validateur PKIX du JDK :
 * {@code messageImprint} SHA-256 égal à l'empreinte attendue ; signature du jeton par le certificat qu'il désigne
 * (ESSCertIDv2, usage timeStamping, validité à l'instant du jeton) ; chemin de ce certificat jusqu'à une ancre de la
 * hiérarchie Vina configurée, à l'instant du jeton. Les ancres viennent de la configuration, jamais de l'export.
 * Révocation non consultée : la vérification est hors ligne, et la clé de la TSA compromise se traite par la CRL
 * publiée de l'AC (VS-181), hors de ce contrôle.
 */
public class VerificationJetonBc implements VerificationJeton {

    private final Set<TrustAnchor> ancres;

    public VerificationJetonBc(List<X509Certificate> ancres) {
        if (ancres.isEmpty()) {
            throw new IllegalStateException("Aucune ancre de la hiérarchie Vina pour vérifier les jetons du journal.");
        }
        this.ancres = ancres.stream().map(a -> new TrustAnchor(a, null)).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public ControleJeton verifier(byte[] der, Empreinte attendue) {
        TimeStampToken jeton;
        try {
            jeton = new TimeStampToken(new CMSSignedData(der));
        } catch (Exception illisible) {
            return new ControleJeton.Invalide(MotifJeton.ILLISIBLE);
        }
        var info = jeton.getTimeStampInfo();
        if (!NISTObjectIdentifiers.id_sha256.equals(info.getMessageImprintAlgOID())
                || !Arrays.equals(info.getMessageImprintDigest(), HexFormat.of().parseHex(attendue.hex()))) {
            return new ControleJeton.Invalide(MotifJeton.EMPREINTE_DIFFERENTE);
        }
        Collection<X509CertificateHolder> signataires = jeton.getCertificates().getMatches(jeton.getSID());
        if (signataires.isEmpty()) {
            return new ControleJeton.Invalide(MotifJeton.CERTIFICAT_HORS_HIERARCHIE);
        }
        X509CertificateHolder signataire = signataires.iterator().next();
        try {
            jeton.validate(new JcaSimpleSignerInfoVerifierBuilder().build(signataire));
        } catch (Exception signature) {
            return new ControleJeton.Invalide(MotifJeton.SIGNATURE_INVALIDE);
        }
        Instant instant = info.getGenTime().toInstant();
        return chaine(signataire, jeton.getCertificates().getMatches(null), instant)
                ? new ControleJeton.Valide(instant) : new ControleJeton.Invalide(MotifJeton.CERTIFICAT_HORS_HIERARCHIE);
    }

    private boolean chaine(X509CertificateHolder signataire, Collection<X509CertificateHolder> portes, Instant instant) {
        try {
            JcaX509CertificateConverter conversion = new JcaX509CertificateConverter();
            List<X509Certificate> intermediaires = new java.util.ArrayList<>();
            for (X509CertificateHolder c : portes) {
                intermediaires.add(conversion.getCertificate(c));
            }
            X509CertSelector cible = new X509CertSelector();
            cible.setCertificate(conversion.getCertificate(signataire));
            PKIXBuilderParameters parametres = new PKIXBuilderParameters(ancres, cible);
            parametres.setRevocationEnabled(false);
            parametres.setDate(Date.from(instant));
            parametres.addCertStore(CertStore.getInstance("Collection", new CollectionCertStoreParameters(intermediaires)));
            CertPathBuilder.getInstance("PKIX").build(parametres);
            return true;
        } catch (GeneralSecurityException horsHierarchie) {
            return false;
        }
    }
}
