package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.ocsp.OCSPObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AccessDescription;
import org.bouncycastle.asn1.x509.AuthorityInformationAccess;
import org.bouncycastle.asn1.x509.AuthorityKeyIdentifier;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.CRLDistPoint;
import org.bouncycastle.asn1.x509.CertificatePolicies;
import org.bouncycastle.asn1.x509.DistributionPoint;
import org.bouncycastle.asn1.x509.DistributionPointName;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.asn1.x509.PolicyInformation;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.Autorites;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.FabriqueCertificats;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AdressePublication;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AutoriteEmettrice;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.SignataireDuModule;

/**
 * Encode les certificats X.509 v3 (RFC 5280) avec Bouncy Castle et les fait signer par le module. Les extensions
 * suivent le profil : basicConstraints et keyUsage critiques, identifiants de clé, politique, puis ce qui tient à
 * l'émettrice (CRL, certificat de l'AC). L'identifiant de clé de l'autorité reprend celui que porte le certificat de
 * l'émettrice, pour que la construction du chemin fonctionne même avec une AC qui n'a pas été émise par ce service.
 */
public final class FabriqueX509 implements FabriqueCertificats, Autorites {

    private static final Map<UsageCle, Integer> BITS = new EnumMap<>(Map.of(
            UsageCle.SIGNATURE_NUMERIQUE, KeyUsage.digitalSignature, UsageCle.NON_REPUDIATION, KeyUsage.nonRepudiation,
            UsageCle.CHIFFREMENT_CLE, KeyUsage.keyEncipherment, UsageCle.CHIFFREMENT_DONNEES, KeyUsage.dataEncipherment,
            UsageCle.ACCORD_CLE, KeyUsage.keyAgreement, UsageCle.SIGNATURE_CERTIFICAT, KeyUsage.keyCertSign,
            UsageCle.SIGNATURE_CRL, KeyUsage.cRLSign));
    private static final int SIGNATURE_CERTIFICAT = 5;

    private final Map<String, AutoriteChargee> autorites;

    public FabriqueX509(Map<String, AutoriteChargee> autorites) {
        this.autorites = Map.copyOf(autorites);
    }

    @Override
    public Optional<AutoriteEmettrice> trouver(String code) {
        return Optional.ofNullable(autorites.get(code)).flatMap(AutoriteChargee::certificat).map(FabriqueX509::decrire);
    }

    static AutoriteEmettrice decrire(X509Certificate certificat) {
        int chemin = certificat.getBasicConstraints();
        boolean[] usages = certificat.getKeyUsage();
        boolean autorite = chemin >= 0 && (usages == null || usages[SIGNATURE_CERTIFICAT]);
        return new AutoriteEmettrice(certificat.getSubjectX500Principal().getName(), certificat.getNotBefore().toInstant(),
                certificat.getNotAfter().toInstant(), autorite,
                autorite && chemin != Integer.MAX_VALUE ? OptionalInt.of(chemin) : OptionalInt.empty());
    }

    @Override
    public byte[] emettre(String code, Emission emission, PublicKey cleSujet) {
        AutoriteChargee autorite = exiger(code);
        X509Certificate emettrice = autorite.certificat()
                .orElseThrow(() -> new IllegalStateException("L'AC « " + code + " » n'a pas encore de certificat."));
        try {
            X500Name nomEmettrice = X500Name.getInstance(emettrice.getSubjectX500Principal().getEncoded());
            X509v3CertificateBuilder constructeur = commencer(nomEmettrice, emission, cleSujet);
            constructeur.addExtension(Extension.authorityKeyIdentifier, false, identifiantEmettrice(emettrice));
            if (autorite.crl().isPresent()) {
                constructeur.addExtension(Extension.cRLDistributionPoints, false, new CRLDistPoint(new DistributionPoint[] {
                        new DistributionPoint(new DistributionPointName(noms(autorite.crl().get())), null, null) }));
            }
            if (autorite.certificatEmettrice().isPresent()) {
                constructeur.addExtension(Extension.authorityInfoAccess, false, new AuthorityInformationAccess(
                        AccessDescription.id_ad_caIssuers, uri(autorite.certificatEmettrice().get())));
            }
            return signer(constructeur, autorite).getEncoded();
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("Émission par l'AC « " + code + " » impossible.", e);
        }
    }

    @Override
    public byte[] autoSigner(String code, Emission emission, PublicKey cle) {
        AutoriteChargee autorite = exiger(code);
        try {
            X509v3CertificateBuilder constructeur = commencer(new X500Name(emission.sujet()), emission, cle);
            constructeur.addExtension(Extension.authorityKeyIdentifier, false,
                    new JcaX509ExtensionUtils().createAuthorityKeyIdentifier(cle));
            X509CertificateHolder certificat = signer(constructeur, autorite);
            if (!certificat.isSignatureValid(new JcaContentVerifierProviderBuilder().build(cle))) {
                throw new IllegalArgumentException("La clé publique fournie n'est pas celle de la racine « " + code + " ».");
            }
            return certificat.getEncoded();
        } catch (IOException | GeneralSecurityException | org.bouncycastle.operator.OperatorCreationException
                 | org.bouncycastle.cert.CertException e) {
            throw new IllegalStateException("Auto-signature de la racine « " + code + " » impossible.", e);
        }
    }

    private AutoriteChargee exiger(String code) {
        AutoriteChargee autorite = autorites.get(code);
        if (autorite == null) {
            throw new IllegalArgumentException("AC inconnue : " + code + ".");
        }
        return autorite;
    }

    private static X509v3CertificateBuilder commencer(X500Name emettrice, Emission emission, PublicKey cle)
            throws IOException, GeneralSecurityException {
        ProfilCertificat profil = emission.profil();
        SubjectPublicKeyInfo infoCle = SubjectPublicKeyInfo.getInstance(cle.getEncoded());
        X509v3CertificateBuilder constructeur = new X509v3CertificateBuilder(emettrice, emission.numero(),
                Date.from(emission.debut()), Date.from(emission.fin()), new X500Name(emission.sujet()), infoCle);
        constructeur.addExtension(Extension.basicConstraints, true, contraintes(profil));
        constructeur.addExtension(Extension.keyUsage, true, new KeyUsage(profil.usages().stream()
                .mapToInt(BITS::get).reduce(0, (a, b) -> a | b)));
        if (!profil.usagesEtendus().isEmpty()) {
            constructeur.addExtension(Extension.extendedKeyUsage, profil.usageEtenduCritique(), new ExtendedKeyUsage(
                    profil.usagesEtendus().stream().map(o -> KeyPurposeId.getInstance(new ASN1ObjectIdentifier(o)))
                            .toArray(KeyPurposeId[]::new)));
        }
        constructeur.addExtension(Extension.subjectKeyIdentifier, false,
                new JcaX509ExtensionUtils().createSubjectKeyIdentifier(infoCle));
        if (profil.politique().isPresent()) {
            constructeur.addExtension(Extension.certificatePolicies, false, new CertificatePolicies(
                    new PolicyInformation(new ASN1ObjectIdentifier(profil.politique().get()))));
        }
        if (profil.ocspSansVerification()) {
            constructeur.addExtension(OCSPObjectIdentifiers.id_pkix_ocsp_nocheck, false, DERNull.INSTANCE);
        }
        return constructeur;
    }

    private static BasicConstraints contraintes(ProfilCertificat profil) {
        if (!profil.autorite()) {
            return new BasicConstraints(false);
        }
        return profil.longueurChemin().isPresent() ? new BasicConstraints(profil.longueurChemin().getAsInt())
                : new BasicConstraints(true);
    }

    static AuthorityKeyIdentifier identifiantEmettrice(X509Certificate emettrice) throws GeneralSecurityException {
        byte[] extension = emettrice.getExtensionValue(Extension.subjectKeyIdentifier.getId());
        if (extension == null) {
            return new JcaX509ExtensionUtils().createAuthorityKeyIdentifier(emettrice.getPublicKey());
        }
        return new AuthorityKeyIdentifier(ASN1OctetString.getInstance(
                ASN1OctetString.getInstance(extension).getOctets()).getOctets());
    }

    private static X509CertificateHolder signer(X509v3CertificateBuilder constructeur, AutoriteChargee autorite)
            throws GeneralSecurityException {
        return constructeur.build(new SignataireDuModule(autorite.cle(), autorite.condensat()));
    }

    private static GeneralNames noms(AdressePublication adresse) {
        return new GeneralNames(uri(adresse));
    }

    private static GeneralName uri(AdressePublication adresse) {
        return new GeneralName(GeneralName.uniformResourceIdentifier, adresse.toString());
    }
}
