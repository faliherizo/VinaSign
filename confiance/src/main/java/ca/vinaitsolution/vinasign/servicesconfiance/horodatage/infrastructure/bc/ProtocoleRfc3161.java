package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.bc;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage.JetonImpossible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.DemandeHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MotifRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PeriodeUsageCle;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.SignataireDuModule;
import java.io.IOException;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.cmp.PKIFailureInfo;
import org.bouncycastle.asn1.cmp.PKIFreeText;
import org.bouncycastle.asn1.cmp.PKIStatus;
import org.bouncycastle.asn1.cmp.PKIStatusInfo;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.tsp.TimeStampResp;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.DigestCalculatorProvider;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.bouncycastle.tsp.TSPException;
import org.bouncycastle.tsp.TimeStampRequest;
import org.bouncycastle.tsp.TimeStampRequestGenerator;
import org.bouncycastle.tsp.TimeStampResponseGenerator;
import org.bouncycastle.tsp.TimeStampTokenGenerator;

/**
 * RFC 3161 par Bouncy Castle (VS-160) : ESSCertIDv2 (SHA-256), heure à la milliseconde, exactitude déclarée, politique
 * Vina ; signature par la clé de la TSA dans le module PKCS#11.
 *
 * <p>Un générateur par jeton : le signataire de contenu de Bouncy Castle n'est pas sûr entre fils d'exécution (spike
 * VS-150, § 3.3). Au démarrage, le certificat de la TSA doit porter l'usage étendu {@code timeStamping} critique, le
 * profil d'unité d'horodatage d'ETSI EN 319 422 et la clé publique de la clé du module.
 */
public class ProtocoleRfc3161 implements ProtocoleHorodatage {

    private final PolitiqueHorodatage politique;
    private final ClePkcs11 cle;
    private final List<X509Certificate> chaine;
    private final String algorithmeSignature;
    private final Set<ASN1ObjectIdentifier> condensesAcceptes;
    private final Map<MotifRefus, byte[]> refus;

    public ProtocoleRfc3161(PolitiqueHorodatage politique, ClePkcs11 cle, List<X509Certificate> chaine) {
        if (chaine == null || chaine.isEmpty()) {
            throw new IllegalStateException("Chaîne de certificats de la TSA absente.");
        }
        this.politique = politique;
        this.cle = cle;
        this.chaine = List.copyOf(chaine);
        this.algorithmeSignature = SignataireDuModule.algorithmeJca(cle);
        this.condensesAcceptes = politique.algorithmesAcceptes().stream().map(ASN1ObjectIdentifier::new).collect(Collectors.toSet());
        exigerUsageHorodatageCritique(this.chaine.get(0));
        exigerProfilUnite(this.chaine.get(0));
        try {
            exigerConcordance();
            this.refus = encoderLesRefus();
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("TSA inutilisable : signature d'essai ou codage impossible.", e);
        }
    }

    /** Lu par Bouncy Castle depuis la valeur brute : le JDK refuse déjà, au décodage, un certificat dont l'usage est mal formé. */
    static void exigerUsageHorodatageCritique(X509Certificate certificat) {
        byte[] valeur = certificat.getExtensionValue(Extension.extendedKeyUsage.getId());
        boolean critique = certificat.getCriticalExtensionOIDs() != null
                && certificat.getCriticalExtensionOIDs().contains(Extension.extendedKeyUsage.getId());
        if (valeur == null || !critique || !seulementHorodatage(valeur)) {
            throw new IllegalStateException("Le certificat de la TSA doit porter le seul usage timeStamping, critique (RFC 3161 § 2.3).");
        }
    }

    /**
     * Profil d'unité d'horodatage (ETSI EN 319 422, VS-162) : usage de clé {@code digitalSignature}, jamais de signature de
     * certificat ni de CRL, et jamais une AC.
     */
    static void exigerProfilUnite(X509Certificate certificat) {
        boolean[] usages = certificat.getKeyUsage();
        if (usages == null || !usages[0] || usages[5] || usages[6] || certificat.getBasicConstraints() != -1) {
            throw new IllegalStateException("Le certificat de la TSA doit être une entité finale à usage digitalSignature "
                    + "(ETSI EN 319 422).");
        }
    }

    /** Période d'usage de la clé, comptée depuis le début de validité du certificat de l'unité. */
    PeriodeUsageCle periode(String unite, Duration usage) {
        X509Certificate certificat = chaine.get(0);
        return PeriodeUsageCle.depuisValidite(unite, certificat.getNotBefore().toInstant(), certificat.getNotAfter().toInstant(), usage);
    }

    private static boolean seulementHorodatage(byte[] valeur) {
        KeyPurposeId[] usages = ExtendedKeyUsage.getInstance(ASN1OctetString.getInstance(valeur).getOctets()).getUsages();
        return usages.length == 1 && usages[0].equals(KeyPurposeId.id_kp_timeStamping);
    }

    private void exigerConcordance() throws GeneralSecurityException, IOException {
        byte[] essai = "concordance-tsa".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        SignataireDuModule signataire = new SignataireDuModule(cle);
        signataire.getOutputStream().write(essai);
        byte[] valeur = signataire.getSignature();
        Signature verification = Signature.getInstance(algorithmeSignature);
        verification.initVerify(chaine.get(0).getPublicKey());
        verification.update(essai);
        if (!verification.verify(valeur)) {
            throw new IllegalStateException("Le certificat de la TSA ne correspond pas à la clé du module.");
        }
    }

    /** Les refus ne dépendent que du motif : codés une fois, au démarrage. */
    private static Map<MotifRefus, byte[]> encoderLesRefus() throws IOException {
        Map<MotifRefus, byte[]> codes = new EnumMap<>(MotifRefus.class);
        for (MotifRefus motif : MotifRefus.values()) {
            PKIStatusInfo statut = new PKIStatusInfo(PKIStatus.rejection, new PKIFreeText(texte(motif)), new PKIFailureInfo(echec(motif)));
            codes.put(motif, new TimeStampResp(statut, null).getEncoded());
        }
        return codes;
    }

    @Override
    public DemandeHorodatage lire(byte[] corps) {
        try {
            TimeStampRequest requete = new TimeStampRequest(corps);
            return new DemandeHorodatage(requete.getMessageImprintAlgOID().getId(), requete.getMessageImprintDigest(),
                    Optional.ofNullable(requete.getNonce()), requete.getCertReq(),
                    Optional.ofNullable(requete.getReqPolicy()).map(ASN1ObjectIdentifier::getId), requete.hasExtensions());
        } catch (IOException | RuntimeException e) {
            throw new DemandeIllisible(e);
        }
    }

    @Override
    public byte[] emettre(DemandeHorodatage demande, BigInteger numeroSerie, Instant instant) {
        TimeStampRequestGenerator requetes = new TimeStampRequestGenerator();
        requetes.setCertReq(demande.certificatDemande());
        // Politique demandée non reprise : le domaine a refusé toute autre que celle de la TSA, que le jeton porte toujours.
        TimeStampRequest requete = requetes.generate(new ASN1ObjectIdentifier(demande.algorithmeOid()), demande.empreinte(),
                demande.nonce().orElse(null));
        try {
            return new TimeStampResponseGenerator(generateur(), condensesAcceptes)
                    .generate(requete, numeroSerie, Date.from(instant)).getEncoded();
        } catch (TSPException | IOException | OperatorCreationException | GeneralSecurityException e) {
            throw new JetonImpossible(e);
        }
    }

    private TimeStampTokenGenerator generateur() throws OperatorCreationException, TSPException, GeneralSecurityException {
        DigestCalculatorProvider condenses = new JcaDigestCalculatorProviderBuilder().build();
        var signataire = new JcaSignerInfoGeneratorBuilder(condenses).build(
                new SignataireDuModule(cle), chaine.get(0));
        TimeStampTokenGenerator generateur = new TimeStampTokenGenerator(signataire,
                condenses.get(new AlgorithmIdentifier(NISTObjectIdentifiers.id_sha256)), new ASN1ObjectIdentifier(politique.oid()));
        generateur.setResolution(TimeStampTokenGenerator.R_MILLISECONDS);
        declarerExactitude(generateur, politique.exactitude());
        generateur.addCertificates(new JcaCertStore(chaine));
        return generateur;
    }

    static void declarerExactitude(TimeStampTokenGenerator generateur, Duration exactitude) {
        generateur.setAccuracySeconds((int) exactitude.toSeconds());
        generateur.setAccuracyMillis(exactitude.toMillisPart());
        generateur.setAccuracyMicros(exactitude.toNanosPart() / 1_000 % 1_000);
    }

    @Override
    public byte[] refuser(MotifRefus motif) {
        return refus.get(motif).clone();
    }

    static int echec(MotifRefus motif) {
        return switch (motif) {
            case ALGORITHME_REFUSE -> PKIFailureInfo.badAlg;
            case DEMANDE_MALFORMEE -> PKIFailureInfo.badDataFormat;
            case POLITIQUE_NON_ACCEPTEE -> PKIFailureInfo.unacceptedPolicy;
            case EXTENSION_NON_ACCEPTEE -> PKIFailureInfo.unacceptedExtension;
            case TEMPS_INDISPONIBLE -> PKIFailureInfo.timeNotAvailable;
            case ECHEC_SYSTEME -> PKIFailureInfo.systemFailure;
        };
    }

    /** Texte du protocole (statusString), destiné aux journaux du client : en anglais, comme les noms de la RFC. */
    static String texte(MotifRefus motif) {
        return switch (motif) {
            case ALGORITHME_REFUSE -> "unrecognized or unsupported hash algorithm";
            case DEMANDE_MALFORMEE -> "malformed request";
            case POLITIQUE_NON_ACCEPTEE -> "requested policy is not supported";
            case EXTENSION_NON_ACCEPTEE -> "extensions are not supported";
            case TEMPS_INDISPONIBLE -> "time source not available within tolerance";
            case ECHEC_SYSTEME -> "signing module unavailable";
        };
    }
}
