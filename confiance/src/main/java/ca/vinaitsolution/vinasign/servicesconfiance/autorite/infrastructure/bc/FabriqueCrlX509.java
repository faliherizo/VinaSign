package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc;

import java.io.IOException;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.CRLNumber;
import org.bouncycastle.asn1.x509.CRLReason;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.Extensions;
import org.bouncycastle.cert.X509v2CRLBuilder;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.FabriqueCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatRevoque;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.SignataireDuModule;

/**
 * CRL v2 (RFC 5280 § 5) signées dans le module par la clé de l'AC : émettrice reprise du sujet de son certificat,
 * cRLNumber et identifiant de clé de l'autorité (tous deux exigés par § 5.2), nextUpdate toujours présent. Le motif
 * « non spécifié » n'est pas porté (§ 5.3.1).
 */
public final class FabriqueCrlX509 implements FabriqueCrl {

    private final Map<String, AutoriteChargee> autorites;

    public FabriqueCrlX509(Map<String, AutoriteChargee> autorites) {
        this.autorites = Map.copyOf(autorites);
    }

    @Override
    public byte[] signerCrl(String code, CrlPubliee crl, List<CertificatRevoque> revoques) {
        X509Certificate emettrice = certificat(code);
        try {
            X509v2CRLBuilder constructeur = new X509v2CRLBuilder(
                    X500Name.getInstance(emettrice.getSubjectX500Principal().getEncoded()), Date.from(crl.debut()));
            constructeur.setNextUpdate(Date.from(crl.fin()));
            constructeur.addExtension(Extension.cRLNumber, false, new CRLNumber(BigInteger.valueOf(crl.numero())));
            constructeur.addExtension(Extension.authorityKeyIdentifier, false, FabriqueX509.identifiantEmettrice(emettrice));
            for (CertificatRevoque revoque : revoques) {
                constructeur.addCRLEntry(revoque.numero(), Date.from(revoque.le()), motif(revoque));
            }
            AutoriteChargee autorite = autorites.get(code);
            return constructeur.build(new SignataireDuModule(autorite.cle(), autorite.condensat())).getEncoded();
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("CRL de l'AC « " + code + " » impossible à signer.", e);
        }
    }

    private X509Certificate certificat(String code) {
        AutoriteChargee autorite = autorites.get(code);
        if (autorite == null) {
            throw new IllegalArgumentException("AC inconnue : " + code + ".");
        }
        return autorite.certificat()
                .orElseThrow(() -> new IllegalStateException("L'AC « " + code + " » n'a pas encore de certificat."));
    }

    private static Extensions motif(CertificatRevoque revoque) throws IOException {
        if (!revoque.porteUnMotif()) {
            return null;
        }
        return new Extensions(new Extension(Extension.reasonCode, false,
                CRLReason.lookup(revoque.raison()).getEncoded()));
    }
}
