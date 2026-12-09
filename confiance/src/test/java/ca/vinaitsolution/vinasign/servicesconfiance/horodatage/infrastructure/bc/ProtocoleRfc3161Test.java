package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.bc;

import ca.vinaitsolution.vinasign.servicesconfiance.ModuleEssai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.JetonSoftHsm;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage.DemandeIllisible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.DemandeHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MotifRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.SignataireDuModule;
import java.math.BigInteger;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.bouncycastle.asn1.cmp.PKIFailureInfo;
import org.bouncycastle.asn1.cmp.PKIStatus;
import org.bouncycastle.asn1.ess.ESSCertIDv2;
import org.bouncycastle.asn1.ess.SigningCertificateV2;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.cms.SignerInformationVerifier;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.tsp.TimeStampRequestGenerator;
import org.bouncycastle.tsp.TimeStampResponse;
import org.bouncycastle.tsp.TimeStampToken;
import org.bouncycastle.tsp.TimeStampTokenGenerator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** VS-160 : jetons signés par une clé de SoftHSM2, vérifiés par Bouncy Castle ; refus du protocole. */
class ProtocoleRfc3161Test {

    static final String SHA256 = "2.16.840.1.101.3.4.2.1";
    static final String POLITIQUE = "1.3.6.1.4.1.32473.1.2";
    /** Dans la validité des certificats d'essai, émis à l'exécution ; à la milliseconde, résolution des jetons. */
    static final Instant T = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
    static final PolitiqueHorodatage POLITIQUE_ESSAI = new PolitiqueHorodatage(POLITIQUE, Set.of(SHA256),
            Duration.ofMillis(1500).plusNanos(250_000), Duration.ofMillis(100), false);

    static CertificatsDEssai certificats;
    static JetonSoftHsm jeton;
    static X509Certificate certificat;
    static ProtocoleRfc3161 protocole;

    @BeforeAll
    static void tsa() throws Exception {
        certificats = new CertificatsDEssai();
        jeton = new JetonSoftHsm("EC", false);
        certificat = certificats.tsa(jeton.paire.getPublic(), true);
        jeton.associer(certificat, certificats.ac.certificat());
        protocole = new ProtocoleRfc3161(POLITIQUE_ESSAI, ouvrir(jeton), List.of(certificat, certificats.ac.certificat()));
    }

    static ClePkcs11 ouvrir(JetonSoftHsm j) {
        return ClePkcs11.ouvrir(j.configuration, JetonSoftHsm.PIN.toCharArray(), j.etiquette);
    }

    static byte[] empreinte(String texte) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(texte.getBytes());
    }

    private static TimeStampToken jeton(DemandeHorodatage demande) throws Exception {
        TimeStampResponse reponse = new TimeStampResponse(protocole.emettre(demande, BigInteger.valueOf(77), T));
        assertThat(reponse.getStatus()).isEqualTo(PKIStatus.GRANTED);
        return reponse.getTimeStampToken();
    }

    @Test
    void le_jeton_est_signe_par_la_cle_du_module_et_porte_politique_nonce_serie_heure_et_exactitude() throws Exception {
        TimeStampToken jeton = jeton(new DemandeHorodatage(SHA256, empreinte("document"), Optional.of(BigInteger.valueOf(123456)),
                true, Optional.empty(), false));
        SignerInformationVerifier verificateur = new JcaSimpleSignerInfoVerifierBuilder().build(certificat);
        jeton.validate(verificateur);
        var info = jeton.getTimeStampInfo();
        assertThat(info.getPolicy().getId()).isEqualTo(POLITIQUE);
        assertThat(info.getNonce()).isEqualTo(BigInteger.valueOf(123456));
        assertThat(info.getSerialNumber()).isEqualTo(BigInteger.valueOf(77));
        assertThat(info.getGenTime().toInstant()).isEqualTo(T);
        assertThat(info.getMessageImprintDigest()).isEqualTo(empreinte("document"));
        assertThat(info.getGenTimeAccuracy().getSeconds()).isEqualTo(1);
        assertThat(info.getGenTimeAccuracy().getMillis()).isEqualTo(500);
        assertThat(info.getGenTimeAccuracy().getMicros()).isEqualTo(250);
        assertThat(jeton.getCertificates().getMatches(null)).hasSize(2);
    }

    @Test
    void le_certificat_de_la_tsa_est_designe_par_ESSCertIDv2_en_SHA256() throws Exception {
        TimeStampToken jeton = jeton(new DemandeHorodatage(SHA256, empreinte("x"), Optional.empty(), false, Optional.of(POLITIQUE), false));
        var attribut = jeton.getSignedAttributes().get(PKCSObjectIdentifiers.id_aa_signingCertificateV2);
        assertThat(attribut).isNotNull();
        ESSCertIDv2 id = SigningCertificateV2.getInstance(attribut.getAttrValues().getObjectAt(0)).getCerts()[0];
        assertThat(id.getHashAlgorithm().getAlgorithm()).isEqualTo(NISTObjectIdentifiers.id_sha256);
        assertThat(id.getCertHash()).isEqualTo(MessageDigest.getInstance("SHA-256").digest(certificat.getEncoded()));
        assertThat(jeton.getTimeStampInfo().getNonce()).isNull();
        assertThat(jeton.getCertificates().getMatches(null)).as("certReq absent : aucun certificat joint").isEmpty();
    }

    @Test
    void une_demande_rfc3161_est_lue_sans_perte() {
        TimeStampRequestGenerator generateur = new TimeStampRequestGenerator();
        generateur.setCertReq(true);
        generateur.setReqPolicy(new org.bouncycastle.asn1.ASN1ObjectIdentifier(POLITIQUE));
        generateur.addExtension(new org.bouncycastle.asn1.ASN1ObjectIdentifier("1.2.3.4"), false, new byte[] {5, 0});
        byte[] der = assertDoesNotThrow(generateur, new byte[32]);
        DemandeHorodatage demande = protocole.lire(der);
        assertThat(demande).isEqualTo(new DemandeHorodatage(SHA256, new byte[32], Optional.of(BigInteger.TWO), true,
                Optional.of(POLITIQUE), true));
        TimeStampRequestGenerator minimal = new TimeStampRequestGenerator();
        DemandeHorodatage simple = protocole.lire(assertDoesNotThrow(minimal, new byte[32]));
        assertThat(simple.politiqueDemandee()).isEmpty();
        assertThat(simple.avecExtensions()).isFalse();
    }

    private static byte[] assertDoesNotThrow(TimeStampRequestGenerator generateur, byte[] empreinte) {
        try {
            return generateur.generate(NISTObjectIdentifiers.id_sha256, empreinte, BigInteger.TWO).getEncoded();
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void un_corps_qui_n_est_pas_une_demande_est_illisible() {
        assertThatThrownBy(() -> protocole.lire(new byte[] {1, 2, 3})).isInstanceOf(DemandeIllisible.class);
        assertThatThrownBy(() -> protocole.lire(new byte[0])).isInstanceOf(DemandeIllisible.class);
    }

    @Test
    void chaque_refus_porte_le_code_d_echec_de_la_rfc() throws Exception {
        int[] attendus = {PKIFailureInfo.badAlg, PKIFailureInfo.badDataFormat, PKIFailureInfo.unacceptedPolicy,
                PKIFailureInfo.unacceptedExtension, PKIFailureInfo.timeNotAvailable, PKIFailureInfo.systemFailure};
        // TSA construite ici et non en @BeforeAll : les refus sont codés au démarrage, l'essai doit couvrir ce codage.
        var tsa = new ProtocoleRfc3161(POLITIQUE_ESSAI, ouvrir(jeton), List.of(certificat));
        int i = 0;
        for (MotifRefus motif : EnumSet.allOf(MotifRefus.class)) {
            TimeStampResponse reponse = new TimeStampResponse(tsa.refuser(motif));
            assertThat(reponse.getStatus()).isEqualTo(PKIStatus.REJECTION);
            assertThat(reponse.getFailInfo().intValue()).as(motif.name()).isEqualTo(attendus[i++]);
            assertThat(reponse.getStatusString()).isNotBlank();
            assertThat(reponse.getTimeStampToken()).isNull();
        }
    }

    @Test
    void un_certificat_sans_usage_timeStamping_critique_est_refuse_au_demarrage() throws Exception {
        X509Certificate nonCritique = certificats.tsa(jeton.paire.getPublic(), false);
        assertThatThrownBy(() -> new ProtocoleRfc3161(POLITIQUE_ESSAI, ouvrir(jeton), List.of(nonCritique)))
                .hasMessageContaining("timeStamping");
        assertThatThrownBy(() -> ProtocoleRfc3161.exigerUsageHorodatageCritique(certificats.ac.certificat()))
                .hasMessageContaining("timeStamping");
        assertThatThrownBy(() -> ProtocoleRfc3161.exigerUsageHorodatageCritique(certificats.autorise.certificat()))
                .as("aucune extension critique").hasMessageContaining("timeStamping");
    }

    @Test
    void un_certificat_qui_ne_porte_pas_la_cle_du_module_est_refuse() throws Exception {
        X509Certificate autreCle = certificats.tsa(certificats.autorise.cles().getPublic(), true);
        assertThatThrownBy(() -> new ProtocoleRfc3161(POLITIQUE_ESSAI, ouvrir(jeton), List.of(autreCle)))
                .hasMessageContaining("ne correspond pas");
    }

    @Test
    void une_cle_rsa_signe_en_SHA256withRSA() throws Exception {
        JetonSoftHsm rsa = new JetonSoftHsm("RSA", false);
        X509Certificate certificatRsa = certificats.tsa(rsa.paire.getPublic(), true);
        rsa.associer(certificatRsa);
        var tsaRsa = new ProtocoleRfc3161(POLITIQUE_ESSAI, ouvrir(rsa), List.of(certificatRsa));
        TimeStampToken jeton = new TimeStampResponse(tsaRsa.emettre(new DemandeHorodatage(SHA256, empreinte("r"), Optional.empty(),
                true, Optional.empty(), false), BigInteger.ONE, T)).getTimeStampToken();
        jeton.validate(new JcaSimpleSignerInfoVerifierBuilder().build(certificatRsa));
        assertThat(jeton.toCMSSignedData().getSignerInfos().iterator().next().getEncryptionAlgOID())
                .isEqualTo(PKCSObjectIdentifiers.sha256WithRSAEncryption.getId());
    }

    @Test
    void sans_chaine_la_tsa_ne_demarre_pas() {
        assertThatThrownBy(() -> new ProtocoleRfc3161(POLITIQUE_ESSAI, ouvrir(jeton), List.of())).hasMessageContaining("absente");
        assertThatThrownBy(() -> new ProtocoleRfc3161(POLITIQUE_ESSAI, ouvrir(jeton), null)).hasMessageContaining("absente");
    }

    @Test
    void une_exactitude_d_une_seconde_ronde_ne_declare_ni_millisecondes_ni_microsecondes() throws Exception {
        TimeStampTokenGenerator generateur = new TimeStampTokenGenerator(
                new org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoGeneratorBuilder().build("SHA256withECDSA",
                        certificats.autorise.cles().getPrivate(), certificats.tsa(certificats.autorise.cles().getPublic(), true)),
                new org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder().build()
                        .get(new org.bouncycastle.asn1.x509.AlgorithmIdentifier(NISTObjectIdentifiers.id_sha256)),
                new org.bouncycastle.asn1.ASN1ObjectIdentifier(POLITIQUE));
        ProtocoleRfc3161.declarerExactitude(generateur, Duration.ofSeconds(1));
        var requete = new TimeStampRequestGenerator().generate(NISTObjectIdentifiers.id_sha256, new byte[32]);
        var precision = generateur.generate(requete, BigInteger.ONE, new java.util.Date()).getTimeStampInfo().getGenTimeAccuracy();
        assertThat(precision.getSeconds()).isEqualTo(1);
        assertThat(precision.getMillis()).isZero();
        assertThat(precision.getMicros()).isZero();
    }

    @Test
    void la_cle_du_module_doit_etre_non_extractible_et_designee_par_son_etiquette() throws Exception {
        JetonSoftHsm extractible = new JetonSoftHsm("EC", true);
        extractible.associer(certificats.tsa(extractible.paire.getPublic(), true));
        assertThatThrownBy(() -> ouvrir(extractible)).hasMessageContaining("extractible");
        JetonSoftHsm nonSensible = new JetonSoftHsm("EC", false, false);
        nonSensible.associer(certificats.tsa(nonSensible.paire.getPublic(), true));
        assertThatThrownBy(() -> ouvrir(nonSensible)).as("non extractible mais non sensible").hasMessageContaining("non sensible");
        JetonSoftHsm sensibleExtractible = new JetonSoftHsm("EC", true, true);
        sensibleExtractible.associer(certificats.tsa(sensibleExtractible.paire.getPublic(), true));
        assertThatThrownBy(() -> ouvrir(sensibleExtractible)).as("sensible mais exportable par enveloppement")
                .hasMessageContaining("extractible");
        assertThatThrownBy(() -> ClePkcs11.ouvrir(jeton.configuration, JetonSoftHsm.PIN.toCharArray(), "absente"))
                .hasMessageContaining("« absente »");
        assertThatThrownBy(() -> ClePkcs11.ouvrir(Path.of("introuvable.cfg"), JetonSoftHsm.PIN.toCharArray(), "x"))
                .hasMessageContaining("inaccessible");
        char[] pin = JetonSoftHsm.PIN.toCharArray();
        ClePkcs11 cle = ClePkcs11.ouvrir(jeton.configuration, pin, jeton.etiquette);
        assertThat(new String(pin)).isEqualTo("\0".repeat(pin.length));
        assertThat(cle.toString()).startsWith("ClePkcs11[").doesNotContain(JetonSoftHsm.PIN);
        assertThatThrownBy(() -> ClePkcs11.ouvrir(Path.of("introuvable.cfg"), null, "x")).hasMessageContaining("inaccessible");
    }


    @Test
    void un_module_qui_ne_signe_plus_rend_JetonImpossible_et_non_une_erreur_brute() throws Exception {
        ModuleEssai module = new ModuleEssai();
        java.security.KeyPair paire = java.security.KeyPairGenerator.getInstance("EC").generateKeyPair();
        X509Certificate certificatLogiciel = certificats.tsa(paire.getPublic(), true);
        var tsa = new ProtocoleRfc3161(POLITIQUE_ESSAI, new ClePkcs11(module, paire.getPrivate()), List.of(certificatLogiciel));
        var demande = new DemandeHorodatage(SHA256, empreinte("p"), Optional.empty(), false, Optional.empty(), false);
        assertThat(new TimeStampResponse(tsa.emettre(demande, BigInteger.ONE, T)).getStatus()).isEqualTo(PKIStatus.GRANTED);
        module.tomberEnPanne();
        assertThatThrownBy(() -> tsa.emettre(demande, BigInteger.TWO, T))
                .isInstanceOf(ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage.JetonImpossible.class)
                .rootCause().isInstanceOf(java.security.NoSuchAlgorithmException.class);
    }

    @Test
    void une_signature_refusee_par_le_module_est_une_erreur_franche() throws Exception {
        java.security.PrivateKey inutilisable = new java.security.PrivateKey() {
            @Override
            public String getAlgorithm() {
                return "EC";
            }

            @Override
            public String getFormat() {
                return null;
            }

            @Override
            public byte[] getEncoded() {
                return null;
            }
        };
        var signataire = new SignataireDuModule(new ClePkcs11(java.security.Security.getProvider("SunEC"), inutilisable));
        signataire.getOutputStream().write(1);
        assertThatThrownBy(signataire::getSignature).hasMessageContaining("Signature par le module PKCS#11 impossible")
                .hasCauseInstanceOf(java.security.InvalidKeyException.class);
    }

    @Test
    void un_certificat_d_un_autre_algorithme_que_la_cle_est_refuse_au_demarrage() throws Exception {
        java.security.KeyPair rsa = java.security.KeyPairGenerator.getInstance("RSA").generateKeyPair();
        X509Certificate certificatRsa = certificats.tsa(rsa.getPublic(), true);
        assertThatThrownBy(() -> new ProtocoleRfc3161(POLITIQUE_ESSAI, ouvrir(jeton), List.of(certificatRsa)))
                .hasMessageContaining("TSA inutilisable");
    }

    private X509Certificate avecUsages(org.bouncycastle.asn1.x509.KeyPurposeId... usages) throws Exception {
        var constructeur = new org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(certificats.ac.certificat(), BigInteger.TEN,
                java.util.Date.from(T.minusSeconds(60)), java.util.Date.from(T.plusSeconds(3600)),
                new org.bouncycastle.asn1.x500.X500Name("CN=Usages"), jeton.paire.getPublic());
        constructeur.addExtension(org.bouncycastle.asn1.x509.Extension.extendedKeyUsage, true,
                new org.bouncycastle.asn1.x509.ExtendedKeyUsage(usages));
        return new org.bouncycastle.cert.jcajce.JcaX509CertificateConverter().getCertificate(constructeur.build(
                new org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256withECDSA").build(certificats.ac.cles().getPrivate())));
    }

    @Test
    void un_seul_usage_etendu_autre_que_l_horodatage_est_refuse() throws Exception {
        X509Certificate serveur = avecUsages(org.bouncycastle.asn1.x509.KeyPurposeId.id_kp_serverAuth);
        assertThatThrownBy(() -> ProtocoleRfc3161.exigerUsageHorodatageCritique(serveur)).hasMessageContaining("seul usage");
    }

    @Test
    void les_refus_codes_au_demarrage_ne_se_partagent_pas_entre_reponses() throws Exception {
        byte[] premier = protocole.refuser(MotifRefus.ALGORITHME_REFUSE);
        premier[0] = 0;
        assertThat(new TimeStampResponse(protocole.refuser(MotifRefus.ALGORITHME_REFUSE)).getStatus()).isEqualTo(PKIStatus.REJECTION);
    }

    @Test
    void un_usage_etendu_portant_un_autre_usage_que_l_horodatage_est_refuse() throws Exception {
        var constructeur = new org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(certificats.ac.certificat(), BigInteger.TEN,
                java.util.Date.from(T.minusSeconds(60)), java.util.Date.from(T.plusSeconds(3600)),
                new org.bouncycastle.asn1.x500.X500Name("CN=TSA et serveur"), jeton.paire.getPublic());
        constructeur.addExtension(org.bouncycastle.asn1.x509.Extension.extendedKeyUsage, true,
                new org.bouncycastle.asn1.x509.ExtendedKeyUsage(new org.bouncycastle.asn1.x509.KeyPurposeId[] {
                        org.bouncycastle.asn1.x509.KeyPurposeId.id_kp_timeStamping, org.bouncycastle.asn1.x509.KeyPurposeId.id_kp_serverAuth}));
        X509Certificate double_ = new org.bouncycastle.cert.jcajce.JcaX509CertificateConverter().getCertificate(constructeur.build(
                new org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256withECDSA").build(certificats.ac.cles().getPrivate())));
        assertThatThrownBy(() -> ProtocoleRfc3161.exigerUsageHorodatageCritique(double_)).hasMessageContaining("seul usage");
    }

    private X509Certificate profil(java.util.function.Consumer<org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder> extensions)
            throws Exception {
        var constructeur = new org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(certificats.ac.certificat(), BigInteger.TWO,
                java.util.Date.from(T.minusSeconds(60)), java.util.Date.from(T.plusSeconds(3600)),
                new org.bouncycastle.asn1.x500.X500Name("CN=Profil"), jeton.paire.getPublic());
        extensions.accept(constructeur);
        return new org.bouncycastle.cert.jcajce.JcaX509CertificateConverter().getCertificate(constructeur.build(
                new org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256withECDSA").build(certificats.ac.cles().getPrivate())));
    }

    private static void ajouter(org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder c, org.bouncycastle.asn1.ASN1ObjectIdentifier oid,
                                org.bouncycastle.asn1.ASN1Encodable valeur) {
        try {
            c.addExtension(oid, true, valeur);
        } catch (org.bouncycastle.cert.CertIOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void le_profil_d_unite_d_horodatage_exige_digitalSignature_sans_signature_de_certificats_ni_de_crl_ni_ac() throws Exception {
        var ku = org.bouncycastle.asn1.x509.Extension.keyUsage;
        ProtocoleRfc3161.exigerProfilUnite(certificat);
        ProtocoleRfc3161.exigerProfilUnite(profil(c -> ajouter(c, ku, new org.bouncycastle.asn1.x509.KeyUsage(
                org.bouncycastle.asn1.x509.KeyUsage.digitalSignature | org.bouncycastle.asn1.x509.KeyUsage.nonRepudiation))));
        for (X509Certificate horsProfil : List.of(
                profil(c -> { }),
                profil(c -> ajouter(c, ku, new org.bouncycastle.asn1.x509.KeyUsage(org.bouncycastle.asn1.x509.KeyUsage.nonRepudiation))),
                profil(c -> ajouter(c, ku, new org.bouncycastle.asn1.x509.KeyUsage(
                        org.bouncycastle.asn1.x509.KeyUsage.digitalSignature | org.bouncycastle.asn1.x509.KeyUsage.keyCertSign))),
                profil(c -> ajouter(c, ku, new org.bouncycastle.asn1.x509.KeyUsage(
                        org.bouncycastle.asn1.x509.KeyUsage.digitalSignature | org.bouncycastle.asn1.x509.KeyUsage.cRLSign))),
                profil(c -> {
                    ajouter(c, ku, new org.bouncycastle.asn1.x509.KeyUsage(org.bouncycastle.asn1.x509.KeyUsage.digitalSignature));
                    ajouter(c, org.bouncycastle.asn1.x509.Extension.basicConstraints, new org.bouncycastle.asn1.x509.BasicConstraints(0));
                }))) {
            assertThatThrownBy(() -> ProtocoleRfc3161.exigerProfilUnite(horsProfil)).hasMessageContaining("ETSI EN 319 422");
        }
    }

    @Test
    void un_certificat_hors_profil_empeche_le_demarrage_de_l_unite() throws Exception {
        X509Certificate sansUsage = profil(c -> ajouter(c, org.bouncycastle.asn1.x509.Extension.extendedKeyUsage,
                new org.bouncycastle.asn1.x509.ExtendedKeyUsage(org.bouncycastle.asn1.x509.KeyPurposeId.id_kp_timeStamping)));
        assertThatThrownBy(() -> new ProtocoleRfc3161(POLITIQUE_ESSAI, ouvrir(jeton), List.of(sansUsage)))
                .hasMessageContaining("ETSI EN 319 422");
    }
}
