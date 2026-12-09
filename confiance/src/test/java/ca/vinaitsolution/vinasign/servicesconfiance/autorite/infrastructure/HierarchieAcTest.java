package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.math.BigInteger;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.cert.CRLReason;
import java.security.cert.CertPathValidator;
import java.security.cert.CertificateFactory;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import org.bouncycastle.asn1.ocsp.OCSPObjectIdentifiers;
import org.bouncycastle.asn1.x509.AuthorityKeyIdentifier;
import org.bouncycastle.asn1.x509.CRLNumber;
import org.bouncycastle.asn1.x509.SubjectKeyIdentifier;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import ca.vinaitsolution.vinasign.servicesconfiance.JetonSoftHsm;
import ca.vinaitsolution.vinasign.servicesconfiance.Pkilint;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat.Demande;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.PublierCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.ArchiveCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AdressePublication;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AutoriteEmettrice.EmissionRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatRevoque;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiqueCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.AutoriteChargee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.FabriqueCrlX509;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.bc.FabriqueX509;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;

/**
 * Hiérarchie d'AC Vina construite comme en production, clés dans le module (SoftHSM2) : cérémonie de la racine P-384,
 * AC « Signatures » et « Infrastructure », puis une TSA et un délégué OCSP. Chaque certificat est validé par le
 * validateur PKIX du JDK et passé à pkilint (RFC 5280), qui ne doit relever aucune erreur.
 */
class HierarchieAcTest {

    private static final String POLITIQUE = "1.3.6.1.4.1.32473.1.1";
    private static final Set<UsageCle> AC = Set.of(UsageCle.SIGNATURE_CERTIFICAT, UsageCle.SIGNATURE_CRL);
    private static final Map<String, ProfilCertificat> PROFILS = Map.of(
            "racine", new ProfilCertificat("racine", true, OptionalInt.of(1), AC, List.of(), false, Optional.empty(),
                    Duration.ofDays(7300), false),
            "ac-emettrice", new ProfilCertificat("ac-emettrice", true, OptionalInt.of(0), AC, List.of(), false,
                    Optional.of(POLITIQUE), Duration.ofDays(3650), false),
            "tsa", new ProfilCertificat("tsa", false, OptionalInt.empty(), Set.of(UsageCle.SIGNATURE_NUMERIQUE),
                    List.of(ProfilCertificat.HORODATAGE), true, Optional.of(POLITIQUE), Duration.ofDays(1095), false),
            "delegue-ocsp", new ProfilCertificat("delegue-ocsp", false, OptionalInt.empty(), Set.of(UsageCle.SIGNATURE_NUMERIQUE),
                    List.of(ProfilCertificat.SIGNATURE_OCSP), false, Optional.empty(), Duration.ofDays(90), true));
    private static final Optional<AdressePublication> CRL = Optional.of(AdressePublication.de("http://pki.exemple.ca/crl/ac.crl"));
    private static final Optional<AdressePublication> AIA = Optional.of(AdressePublication.de("http://pki.exemple.ca/ac/ac.cer"));

    private static JetonSoftHsm jetonRacine;
    private static JetonSoftHsm jetonSignatures;
    private static JetonSoftHsm jetonInfrastructure;
    private static X509Certificate racine;
    private static X509Certificate signatures;
    private static X509Certificate infrastructure;
    private static final List<String> journal = new ArrayList<>();
    private static final AtomicLong serie = new AtomicLong(0x1000);
    private static Instant maintenant;

    @BeforeAll
    static void ceremonie() throws Exception {
        maintenant = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        jetonRacine = JetonSoftHsm.cle("EC", "secp384r1");
        jetonSignatures = JetonSoftHsm.cle("EC", "secp256r1");
        jetonInfrastructure = JetonSoftHsm.cle("RSA", "3072");
        racine = x509(cas(Map.of("racine", charge(jetonRacine, null, "SHA-384")), 0)
                .autoSigner("racine", "racine", "CN=Racine Vina ESSAI,O=Vina IT Solution,C=CA", jetonRacine.paire.getPublic()));
        EmettreCertificat parRacine = cas(Map.of("racine", charge(jetonRacine, racine, "SHA-384")), 1);
        signatures = x509(parRacine.emettre(new Demande("racine", "ac-emettrice", "CN=AC Signatures Vina ESSAI,O=Vina IT Solution,C=CA",
                jetonSignatures.paire.getPublic())));
        infrastructure = x509(parRacine.emettre(new Demande("racine", "ac-emettrice",
                "CN=AC Infrastructure Vina ESSAI,O=Vina IT Solution,C=CA", jetonInfrastructure.paire.getPublic())));
    }

    private static AutoriteChargee charge(JetonSoftHsm jeton, X509Certificate certificat, String condensat) {
        return new AutoriteChargee(new ClePkcs11(jeton.module, jeton.paire.getPrivate()), Optional.ofNullable(certificat),
                condensat, CRL, AIA);
    }

    private static EmettreCertificat cas(Map<String, AutoriteChargee> autorites, long secondes) {
        FabriqueX509 fabrique = new FabriqueX509(autorites);
        return new EmettreCertificat(PROFILS, fabrique, fabrique, new EmettreCertificat.Collaborateurs((ac, e) -> { },
                (ac, e) -> journal.add(ac + " " + e.profil().code()), () -> BigInteger.valueOf(serie.incrementAndGet()),
                Clock.fixed(maintenant.plusSeconds(secondes), ZoneOffset.UTC)));
    }

    static X509Certificate x509(byte[] der) throws Exception {
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
    }

    private static void valider(X509Certificate... chemin) throws Exception {
        PKIXParameters parametres = new PKIXParameters(Set.of(new TrustAnchor(racine, null)));
        parametres.setRevocationEnabled(false);
        parametres.setDate(java.util.Date.from(maintenant.plusSeconds(5)));
        CertPathValidator.getInstance("PKIX").validate(
                CertificateFactory.getInstance("X.509").generateCertPath(List.of(chemin)), parametres);
    }

    @Test
    void la_racine_est_auto_signee_en_p384_sha384_et_contraint_le_chemin() throws Exception {
        racine.verify(racine.getPublicKey());
        assertThat(racine.getSigAlgName()).isEqualTo("SHA384withECDSA");
        assertThat(racine.getBasicConstraints()).isEqualTo(1);
        assertThat(racine.getSubjectX500Principal()).isEqualTo(racine.getIssuerX500Principal());
        assertThat(racine.getNotAfter().toInstant()).isEqualTo(maintenant.plus(Duration.ofDays(7300)));
        assertThat(racine.getExtensionValue(Extension.cRLDistributionPoints.getId())).isNull();
        assertThat(Pkilint.erreurs(racine)).isEmpty();
    }

    @Test
    void les_ac_signatures_et_infrastructure_sont_valides_sous_la_racine() throws Exception {
        valider(signatures);
        valider(infrastructure);
        assertThat(signatures.getBasicConstraints()).isZero();
        assertThat(infrastructure.getPublicKey().getAlgorithm()).isEqualTo("RSA");
        assertThat(signatures.getKeyUsage()).containsExactly(false, false, false, false, false, true, true, false, false);
        assertThat(signatures.getExtensionValue(Extension.cRLDistributionPoints.getId())).isNotNull();
        assertThat(signatures.getExtensionValue(Extension.authorityInfoAccess.getId())).isNotNull();
        assertThat(Pkilint.erreurs(signatures)).isEmpty();
        assertThat(Pkilint.erreurs(infrastructure)).isEmpty();
    }

    @Test
    void une_tsa_et_un_delegue_ocsp_sont_emis_par_les_ac_en_ligne() throws Exception {
        var cleTsa = KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic();
        var cleOcsp = KeyPairGenerator.getInstance("RSA").generateKeyPair().getPublic();
        X509Certificate tsa = x509(cas(Map.of("signatures", charge(jetonSignatures, signatures, "SHA-256")), 2)
                .emettre(new Demande("signatures", "tsa", "CN=VinaSign Time ESSAI,O=Vina IT Solution,C=CA", cleTsa)));
        X509Certificate ocsp = x509(cas(Map.of("infrastructure", charge(jetonInfrastructure, infrastructure, "SHA-256")), 2)
                .emettre(new Demande("infrastructure", "delegue-ocsp", "CN=OCSP Vina ESSAI,O=Vina IT Solution,C=CA", cleOcsp)));
        valider(tsa, signatures);
        valider(ocsp, infrastructure);
        assertThat(tsa.getCriticalExtensionOIDs()).contains(Extension.extendedKeyUsage.getId());
        assertThat(tsa.getExtendedKeyUsage()).containsExactly(ProfilCertificat.HORODATAGE);
        assertThat(ocsp.getSigAlgName()).isEqualTo("SHA256withRSA");
        assertThat(ocsp.getExtensionValue(OCSPObjectIdentifiers.id_pkix_ocsp_nocheck.getId())).isNotNull();
        assertThat(Pkilint.erreurs(tsa)).isEmpty();
        assertThat(Pkilint.erreurs(ocsp)).isEmpty();
        assertThat(journal).contains("racine racine", "racine ac-emettrice", "signatures tsa", "infrastructure delegue-ocsp");
    }

    @Test
    void une_ac_emettrice_ne_peut_pas_creer_de_sous_ac() {
        EmettreCertificat parSignatures = cas(Map.of("signatures", charge(jetonSignatures, signatures, "SHA-256")), 2);
        assertThatThrownBy(() -> parSignatures.emettre(new Demande("signatures", "ac-emettrice", "CN=Sous AC",
                jetonInfrastructure.paire.getPublic()))).isInstanceOf(EmissionRefusee.class);
    }

    @Test
    void une_cle_publique_etrangere_ne_peut_pas_etre_auto_signee_par_la_racine() {
        var etrangere = jetonSignatures.paire.getPublic();
        var fabrique = new FabriqueX509(Map.of("racine", charge(jetonRacine, null, "SHA-384")));
        Emission emission = new Emission(PROFILS.get("racine"), "CN=Racine", BigInteger.ONE, maintenant, maintenant.plusSeconds(60));
        assertThatThrownBy(() -> fabrique.autoSigner("racine", emission, etrangere))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("n'est pas celle de la racine");
    }

    @Test
    void une_ac_inconnue_ou_sans_certificat_ne_peut_pas_emettre() {
        var fabrique = new FabriqueX509(Map.of("racine", charge(jetonRacine, null, "SHA-384")));
        Emission emission = new Emission(PROFILS.get("tsa"), "CN=x", BigInteger.ONE, maintenant, maintenant.plusSeconds(60));
        var cle = jetonSignatures.paire.getPublic();
        assertThat(fabrique.trouver("racine")).isEmpty();
        assertThat(fabrique.trouver("absente")).isEmpty();
        assertThatThrownBy(() -> fabrique.emettre("absente", emission, cle)).hasMessageContaining("AC inconnue");
        assertThatThrownBy(() -> fabrique.emettre("racine", emission, cle)).hasMessageContaining("pas encore de certificat");
    }

    @Test
    void un_module_sans_mecanisme_de_signature_fait_echouer_l_emission_sans_certificat() throws Exception {
        var cleLogicielle = KeyPairGenerator.getInstance("EC").generateKeyPair();
        var horsService = new AutoriteChargee(new ClePkcs11(Security.getProvider("SUN"), cleLogicielle.getPrivate()),
                Optional.of(signatures), "SHA-256", Optional.empty(), Optional.empty());
        var fabrique = new FabriqueX509(Map.of("ac", horsService));
        Emission feuille = new Emission(PROFILS.get("tsa"), "CN=x", BigInteger.ONE, maintenant, maintenant.plusSeconds(60));
        Emission auto = new Emission(PROFILS.get("racine"), "CN=x", BigInteger.ONE, maintenant, maintenant.plusSeconds(60));
        assertThatThrownBy(() -> fabrique.emettre("ac", feuille, cleLogicielle.getPublic()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Émission par l'AC « ac » impossible");
        assertThatThrownBy(() -> fabrique.autoSigner("ac", auto, cleLogicielle.getPublic()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Auto-signature");
    }

    @Test
    void sans_crl_ni_aia_le_certificat_n_en_porte_pas() throws Exception {
        var sansPublication = new AutoriteChargee(new ClePkcs11(jetonSignatures.module, jetonSignatures.paire.getPrivate()),
                Optional.of(signatures), "SHA-512", Optional.empty(), Optional.empty());
        var fabrique = new FabriqueX509(Map.of("signatures", sansPublication));
        Emission emission = new Emission(PROFILS.get("tsa"), "CN=x", BigInteger.TEN, maintenant, maintenant.plusSeconds(60));
        X509Certificate tsa = x509(fabrique.emettre("signatures", emission, KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic()));
        assertThat(tsa.getExtensionValue(Extension.cRLDistributionPoints.getId())).isNull();
        assertThat(tsa.getExtensionValue(Extension.authorityInfoAccess.getId())).isNull();
        assertThat(tsa.getSigAlgName()).isEqualTo("SHA512withECDSA");
    }

    private static final PolitiqueCrl SEMESTRIELLE = new PolitiqueCrl(Duration.ofDays(182), Duration.ofDays(190));

    private static X509CRL publierCrl(String code, AutoriteChargee autorite, List<CertificatRevoque> revoques) throws Exception {
        Map<String, byte[]> archive = new java.util.HashMap<>();
        ArchiveCrl enMemoire = new ArchiveCrl() {
            @Override
            public Optional<CrlPubliee> derniere(String ac) {
                return Optional.empty();
            }

            @Override
            public void enregistrer(String ac, CrlPubliee crl, byte[] der) {
                archive.put(ac, der);
            }

            @Override
            public Optional<byte[]> courante(String ac) {
                return Optional.ofNullable(archive.get(ac));
            }
        };
        new PublierCrl(Map.of(code, SEMESTRIELLE), enMemoire, new FabriqueCrlX509(Map.of(code, autorite)),
                new PublierCrl.Sources((ac, instant) -> revoques, (ac, crl) -> journal.add("crl " + ac + " " + crl.numero()),
                        Clock.fixed(maintenant, ZoneOffset.UTC))).publierSiNecessaire(code).orElseThrow();
        byte[] der = enMemoire.courante(code).orElseThrow();
        assertThat(Pkilint.erreursCrl(der)).isEmpty();
        return (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(new ByteArrayInputStream(der));
    }

    /** openssl crl -verify : la signature de la CRL est vérifiée avec le certificat de son émettrice. */
    private static String opensslVerifie(X509CRL crl, X509Certificate... autorites) throws Exception {
        Path dossier = Files.createTempDirectory("crl");
        Files.write(dossier.resolve("crl.der"), crl.getEncoded());
        StringBuilder pem = new StringBuilder();
        for (X509Certificate ac : autorites) {
            pem.append("-----BEGIN CERTIFICATE-----\n")
                    .append(Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(ac.getEncoded()))
                    .append("\n-----END CERTIFICATE-----\n");
        }
        Files.writeString(dossier.resolve("ac.pem"), pem);
        Process openssl = new ProcessBuilder("openssl", "crl", "-inform", "DER", "-in", dossier.resolve("crl.der").toString(),
                "-CAfile", dossier.resolve("ac.pem").toString(), "-verify", "-noout").redirectErrorStream(true).start();
        String sortie = new String(openssl.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        assertThat(openssl.waitFor()).as(sortie).isZero();
        return sortie;
    }

    @Test
    void la_racine_publie_sa_crl_semestrielle_verifiee_par_openssl() throws Exception {
        X509CRL crl = publierCrl("racine", charge(jetonRacine, racine, "SHA-384"), List.of());
        assertThat(opensslVerifie(crl, racine)).contains("verify OK");
        assertThat(crl.getIssuerX500Principal()).isEqualTo(racine.getSubjectX500Principal());
        assertThat(crl.getSigAlgName()).isEqualTo("SHA384withECDSA");
        assertThat(crl.getThisUpdate().toInstant()).isEqualTo(maintenant);
        assertThat(crl.getNextUpdate().toInstant()).isEqualTo(maintenant.plus(Duration.ofDays(190)));
        assertThat(crl.getRevokedCertificates()).isNull();
        assertThat(CRLNumber.getInstance(JcaX509ExtensionUtils.parseExtensionValue(
                crl.getExtensionValue(Extension.cRLNumber.getId()))).getCRLNumber()).isEqualTo(BigInteger.ONE);
        assertThat(crl.getExtensionValue(Extension.authorityKeyIdentifier.getId()))
                .isEqualTo(racine.getExtensionValue(Extension.authorityKeyIdentifier.getId()));
        assertThat(journal).contains("crl racine 1");
    }

    @Test
    void la_crl_d_une_ac_en_rsa_porte_le_motif_sauf_non_specifie() throws Exception {
        CertificatRevoque compromis = new CertificatRevoque(BigInteger.valueOf(0x51), maintenant.minusSeconds(120), 1);
        CertificatRevoque sansMotif = new CertificatRevoque(BigInteger.valueOf(0x52), maintenant.minusSeconds(60), 0);
        X509CRL crl = publierCrl("infrastructure", charge(jetonInfrastructure, infrastructure, "SHA-256"),
                List.of(compromis, sansMotif));
        assertThat(opensslVerifie(crl, racine, infrastructure)).contains("verify OK");
        assertThat(crl.getSigAlgName()).isEqualTo("SHA256withRSA");
        assertThat(crl.getRevokedCertificate(compromis.numero()).getRevocationReason()).isEqualTo(CRLReason.KEY_COMPROMISE);
        assertThat(crl.getRevokedCertificate(compromis.numero()).getRevocationDate().toInstant()).isEqualTo(compromis.le());
        assertThat(crl.getRevokedCertificate(sansMotif.numero()).hasExtensions()).isFalse();
        assertThat(AuthorityKeyIdentifier.getInstance(JcaX509ExtensionUtils.parseExtensionValue(
                crl.getExtensionValue(Extension.authorityKeyIdentifier.getId()))).getKeyIdentifier())
                .isEqualTo(SubjectKeyIdentifier.getInstance(JcaX509ExtensionUtils.parseExtensionValue(
                        infrastructure.getExtensionValue(Extension.subjectKeyIdentifier.getId()))).getKeyIdentifier());
        crl.verify(infrastructure.getPublicKey());
    }

    @Test
    void une_ac_inconnue_sans_certificat_ou_sans_mecanisme_ne_signe_pas_de_crl() throws Exception {
        CrlPubliee crl = new CrlPubliee(1, maintenant, maintenant.plusSeconds(60));
        var cleLogicielle = KeyPairGenerator.getInstance("EC").generateKeyPair();
        var fabrique = new FabriqueCrlX509(Map.of("racine", charge(jetonRacine, null, "SHA-384"),
                "ac", new AutoriteChargee(new ClePkcs11(Security.getProvider("SUN"), cleLogicielle.getPrivate()),
                        Optional.of(signatures), "SHA-256", Optional.empty(), Optional.empty())));
        assertThatThrownBy(() -> fabrique.signerCrl("absente", crl, List.of())).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("AC inconnue");
        assertThatThrownBy(() -> fabrique.signerCrl("racine", crl, List.of())).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("pas encore de certificat");
        assertThatThrownBy(() -> fabrique.signerCrl("ac", crl, List.of())).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CRL de l'AC « ac » impossible à signer");
    }
}
