package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AuthorityKeyIdentifier;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.Test;

import ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.JetonSoftHsm;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AutoriteEmettrice;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;

class FabriqueX509Test {

    private static final ProfilCertificat FEUILLE = new ProfilCertificat("feuille", false, OptionalInt.empty(),
            Set.of(UsageCle.SIGNATURE_NUMERIQUE), List.of(), false, Optional.empty(), Duration.ofDays(1), false);

    private static X509Certificate certificat(KeyPair cles, BasicConstraints contraintes, Integer usages) throws Exception {
        var constructeur = new JcaX509v3CertificateBuilder(new X500Name("CN=Essai"), BigInteger.ONE,
                Date.from(Instant.now().minusSeconds(60)), Date.from(Instant.now().plus(Duration.ofDays(1))),
                new X500Name("CN=Essai"), cles.getPublic());
        constructeur.addExtension(Extension.basicConstraints, true, contraintes);
        if (usages != null) {
            constructeur.addExtension(Extension.keyUsage, true, new KeyUsage(usages));
        }
        return new JcaX509CertificateConverter().getCertificate(
                constructeur.build(new JcaContentSignerBuilder("SHA256withECDSA").build(cles.getPrivate())));
    }

    private static KeyPair paire() throws Exception {
        return KeyPairGenerator.getInstance("EC").generateKeyPair();
    }

    @Test
    void une_ac_sans_usage_de_cle_ni_longueur_de_chemin_est_une_ac_sans_contrainte() throws Exception {
        AutoriteEmettrice ac = FabriqueX509.decrire(certificat(paire(), new BasicConstraints(true), null));
        assertThat(ac.autorite()).isTrue();
        assertThat(ac.longueurChemin()).isEmpty();
        assertThat(ac.nom()).isEqualTo("CN=Essai");
    }

    @Test
    void une_ac_qui_ne_peut_pas_signer_de_certificat_n_est_pas_une_emettrice() throws Exception {
        assertThat(FabriqueX509.decrire(certificat(paire(), new BasicConstraints(0), KeyUsage.cRLSign)).autorite()).isFalse();
        assertThat(FabriqueX509.decrire(certificat(paire(), new BasicConstraints(false), KeyUsage.digitalSignature)).autorite())
                .isFalse();
        AutoriteEmettrice contrainte = FabriqueX509.decrire(certificat(paire(), new BasicConstraints(2), KeyUsage.keyCertSign));
        assertThat(contrainte.longueurChemin()).hasValue(2);
    }

    @Test
    void sans_identifiant_de_cle_chez_l_emettrice_il_est_calcule_d_apres_sa_cle_publique() throws Exception {
        CertificatsDEssai essai = new CertificatsDEssai();
        JetonSoftHsm jeton = new JetonSoftHsm("EC", false);
        X509Certificate ac = essai.acSubordonnee(jeton.paire.getPublic(), "AC sans SKI");
        assertThat(ac.getExtensionValue(Extension.subjectKeyIdentifier.getId())).isNull();
        var fabrique = new FabriqueX509(Map.of("ac", new AutoriteChargee(new ClePkcs11(jeton.module, jeton.paire.getPrivate()),
                Optional.of(ac), "SHA-256", Optional.empty(), Optional.empty())));
        Instant debut = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        byte[] der = fabrique.emettre("ac", new Emission(FEUILLE, "CN=x", BigInteger.TWO, debut, debut.plusSeconds(60)),
                paire().getPublic());
        var emis = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
        emis.verify(ac.getPublicKey());
        byte[] aki = org.bouncycastle.asn1.ASN1OctetString.getInstance(
                emis.getExtensionValue(Extension.authorityKeyIdentifier.getId())).getOctets();
        assertThat(AuthorityKeyIdentifier.getInstance(aki).getKeyIdentifier())
                .isEqualTo(new JcaX509ExtensionUtils().createAuthorityKeyIdentifier(ac.getPublicKey()).getKeyIdentifier());
        assertThat(fabrique.trouver("ac")).isPresent();

        var acLibre = new ProfilCertificat("ac-libre", true, OptionalInt.empty(),
                Set.of(UsageCle.SIGNATURE_CERTIFICAT, UsageCle.SIGNATURE_CRL), List.of(), false, Optional.empty(), Duration.ofDays(1), false);
        byte[] sousAc = fabrique.emettre("ac", new Emission(acLibre, "CN=Sous AC", BigInteger.TEN, debut, debut.plusSeconds(60)),
                paire().getPublic());
        var libre = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(sousAc));
        assertThat(libre.getBasicConstraints()).as("AC sans longueur de chemin : non contrainte").isEqualTo(Integer.MAX_VALUE);
    }
}
