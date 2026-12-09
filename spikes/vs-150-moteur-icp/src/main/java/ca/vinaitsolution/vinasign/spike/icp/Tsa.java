package ca.vinaitsolution.vinasign.spike.icp;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.cmp.PKIFailureInfo;
import org.bouncycastle.asn1.cmp.PKIStatus;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.DigestCalculator;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.bouncycastle.tsp.TimeStampRequest;
import org.bouncycastle.tsp.TimeStampResponseGenerator;
import org.bouncycastle.tsp.TimeStampTokenGenerator;

/**
 * TSA RFC 3161 : condensés SHA-2 seulement (SHA-1 refusé, badAlg), ESSCertIDv2, nonce et certReq honorés, précision
 * déclarée, numéro de série aléatoire. Refuse d'émettre (timeNotAvailable) quand l'écart d'horloge mesuré dépasse la
 * tolérance : un jeton faux est pire que pas de jeton.
 */
final class Tsa {

    static final long TOLERANCE_MS = 100;
    private static final Set<ASN1ObjectIdentifier> ACCEPTES = Set.of(
            NISTObjectIdentifiers.id_sha256, NISTObjectIdentifiers.id_sha384, NISTObjectIdentifiers.id_sha512);

    /** Écart d'horloge mesuré (ms). En production : lu de chrony ; ici réglable pour l'essai de refus. */
    final AtomicLong ecartMs = new AtomicLong();
    private final Hierarchie.Emis tsa;
    private final Hierarchie hierarchie;
    private final SecureRandom alea = new SecureRandom();
    private final Clock horloge = Clock.systemUTC();

    Tsa(Hierarchie hierarchie) {
        this.hierarchie = hierarchie;
        this.tsa = hierarchie.emis.get("tsa");
    }

    byte[] repondre(byte[] corps) throws Exception {
        TimeStampResponseGenerator reponses = new TimeStampResponseGenerator(generateur(), ACCEPTES);
        if (Math.abs(ecartMs.get()) > TOLERANCE_MS) {
            return reponses.generateFailResponse(PKIStatus.REJECTION, PKIFailureInfo.timeNotAvailable,
                    "ecart d'horloge hors tolerance").getEncoded();
        }
        TimeStampRequest requete = new TimeStampRequest(corps);
        return reponses.generate(requete, new BigInteger(127, alea), Date.from(horloge.instant())).getEncoded();
    }

    /** Un générateur par requête : le signataire de contenu de BC n'est pas sûr entre fils d'exécution. */
    private TimeStampTokenGenerator generateur() throws Exception {
        var condenses = new JcaDigestCalculatorProviderBuilder().build();
        DigestCalculator sha256 = condenses.get(new org.bouncycastle.asn1.x509.AlgorithmIdentifier(NISTObjectIdentifiers.id_sha256));
        var signataire = new JcaSignerInfoGeneratorBuilder(condenses).build(
                new JcaContentSignerBuilder("SHA256withECDSA").setProvider(hierarchie.hsm.fournisseur()).build(tsa.cle()),
                tsa.certificat());
        TimeStampTokenGenerator generateur = new TimeStampTokenGenerator(signataire, sha256, Profils.POLITIQUE_TSA);
        generateur.setAccuracyMillis(1);
        generateur.addCertificates(new JcaCertStore(List.of(tsa.certificat())));
        return generateur;
    }
}
