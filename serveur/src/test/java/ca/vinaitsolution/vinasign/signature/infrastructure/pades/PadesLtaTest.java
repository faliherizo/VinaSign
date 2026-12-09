package ca.vinaitsolution.vinasign.signature.infrastructure.pades;

import ca.vinaitsolution.vinasign.signature.infrastructure.cle.ClePkcs12;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.CRLDistPoint;
import org.bouncycastle.asn1.x509.DistributionPoint;
import org.bouncycastle.asn1.x509.DistributionPointName;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.cert.X509v2CRLBuilder;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cert.jcajce.JcaX509CRLConverter;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.bouncycastle.tsp.TSPAlgorithms;
import org.bouncycastle.tsp.TimeStampRequest;
import org.bouncycastle.tsp.TimeStampResponseGenerator;
import org.bouncycastle.tsp.TimeStampToken;
import org.bouncycastle.tsp.TimeStampTokenGenerator;
import org.bouncycastle.cms.CMSSignedData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * PAdES-B-LTA (ETSI EN 319 142-1 ; addenda 4, Q4) vérifié par lecture indépendante du fichier : signature CAdES
 * horodatée, DSS portant la chaîne, le certificat de l'autorité d'horodatage et la liste de révocation publiée par
 * l'émetteur, puis horodatage de document couvrant le tout. Autorité de certification, liste et horodatage servis
 * localement.
 */
class PadesLtaTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-11-20T12:00:00Z"), ZoneOffset.UTC);

    private HttpServer serveur;
    private String base;
    private KeyPair cleCa;
    private X509Certificate ca;
    private final KeyPairGenerator generateur = cles();
    /** Dernier cachet émis par l'AC de test, et sa date de révocation si l'essai le révoque (CRL et OCSP). */
    private volatile BigInteger dernierCachet;
    private volatile Date cachetRevoqueLe;

    @BeforeEach
    void demarrer() throws Exception {
        cleCa = generateur.generateKeyPair();
        ca = certificat(new X500Name("CN=AC de test"), cleCa, new X500Name("CN=AC de test"), cleCa, null, false);
        serveur = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        base = "http://127.0.0.1:" + serveur.getAddress().getPort();
        serveur.createContext("/crl", ex -> repondre(ex, crl()));
        serveur.createContext("/ocsp", ex -> repondre(ex, ocsp(ex.getRequestBody().readAllBytes())));
        serveur.createContext("/ocsp-refus", ex -> {
            try {
                repondre(ex, new org.bouncycastle.cert.ocsp.OCSPRespBuilder().build(org.bouncycastle.cert.ocsp.OCSPRespBuilder.UNAUTHORIZED, null).getEncoded());
            } catch (org.bouncycastle.cert.ocsp.OCSPException e) {
                throw new java.io.IOException(e);
            }
        });
        KeyPair cleTsa = generateur.generateKeyPair();
        X509Certificate tsa = certificat(new X500Name("CN=Autorité d'horodatage"), cleTsa, new X500Name("CN=AC de test"), cleCa, null, true);
        serveur.createContext("/tsa", ex -> repondre(ex, jeton(ex.getRequestBody().readAllBytes(), cleTsa, tsa)));
        serveur.start();
    }

    /** Vérificateur dont la liste de confiance ne contient que l'AC de test (VS-190). */
    private ca.vinaitsolution.vinasign.signature.infrastructure.verification.VerificateurPades verificateur() throws Exception {
        byte[] ancre = ca.getEncoded();
        return new ca.vinaitsolution.vinasign.signature.infrastructure.verification.VerificateurPades(() -> List.of(ancre), HORLOGE);
    }

    @AfterEach
    void arreter() {
        serveur.stop(0);
    }

    @Test
    void avec_autorite_le_pdf_scelle_atteint_pades_b_lta(@TempDir Path dossier) throws Exception {
        CachetPades cachet = new CachetPades(new ClePkcs12(magasin(dossier, base + "/crl", base + "/ocsp"), "secret".toCharArray()), base + "/tsa", HORLOGE);
        assertEquals("PAdES-B-LTA", cachet.niveauPades());
        byte[] scelle = cachet.scellerPdf(pdf(), "Certificat de signature IQ-1");
        try (PDDocument doc = PDDocument.load(scelle)) {
            List<PDSignature> signatures = doc.getSignatureDictionaries();
            assertEquals(2, signatures.size(), "signature puis horodatage de document");
            assertEquals(PDSignature.SUBFILTER_ETSI_CADES_DETACHED.getName(), signatures.get(0).getSubFilter());
            PDSignature horodatage = signatures.get(1);
            assertEquals("ETSI.RFC3161", horodatage.getSubFilter());
            assertEquals("DocTimeStamp", horodatage.getCOSObject().getNameAsString(COSName.TYPE));
            TimeStampToken t = new TimeStampToken(new CMSSignedData(ContenuSignature.sansBourrage(horodatage.getContents(scelle))));
            assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(horodatage.getSignedContent(scelle)),
                    t.getTimeStampInfo().getMessageImprintDigest(), "l'horodatage couvre le document, DSS compris");
            int[] plage = horodatage.getByteRange();
            assertEquals(scelle.length, plage[2] + plage[3]);
            COSDictionary dss = doc.getDocumentCatalog().getCOSObject().getCOSDictionary(COSName.getPDFName("DSS"));
            List<String> sujets = sujets((COSArray) dss.getDictionaryObject(COSName.getPDFName("Certs")));
            assertTrue(sujets.containsAll(List.of("CN=Cachet IQ", "CN=AC de test", "CN=Autorité d'horodatage")), sujets.toString());
            assertEquals(1, ((COSArray) dss.getDictionaryObject(COSName.getPDFName("CRLs"))).size(), "liste de révocation de l'émetteur");
            COSArray ocsp = (COSArray) dss.getDictionaryObject(COSName.getPDFName("OCSPs"));
            assertEquals(1, ocsp.size(), "réponse OCSP du cachet");
            try (var in = ((COSStream) ocsp.getObject(0)).createInputStream()) {
                var reponse = (org.bouncycastle.cert.ocsp.BasicOCSPResp) new org.bouncycastle.cert.ocsp.OCSPResp(in.readAllBytes()).getResponseObject();
                assertNull(reponse.getResponses()[0].getCertStatus(), "statut « bon »");
            }
        }
        var rapport = verificateur().pdf(scelle);
        assertTrue(rapport.integre(), "vérification indépendante : intègre");
        assertEquals("PAdES-B-LTA", rapport.niveau());
        assertTrue(rapport.signatures().stream().anyMatch(x -> x.horodatageDeDocument() && x.valide()));
        assertTrue(rapport.signatures().stream().allMatch(x -> x.ancreDeConfiance()), "cachet et TSA remontent à l'AC de test");
        assertTrue(rapport.surListeDeConfiance(), rapport.toString());
        byte[] p7s = cachet.signerDetache("contenu".getBytes());
        assertNotNull(p7s);
    }

    /**
     * VS-163 : sur tout le chemin de signature, d'horodatage et de statut (scellement LTA, renouvellement, CMS détaché,
     * empreinte), seuls les points de service de Vina sont appelés. Chaque requête sortante de la JVM passe par le
     * sélecteur de mandataire par défaut, qui les relève toutes ; ici, Vina est le serveur d'essai, qui sert la TSA,
     * l'OCSP et la CRL que portent les certificats.
     */
    @Test
    void aucun_hote_tiers_n_est_appele_pour_signer_horodater_et_collecter_le_statut(@TempDir Path dossier) throws Exception {
        List<java.net.URI> appels = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        java.net.ProxySelector precedent = java.net.ProxySelector.getDefault();
        java.net.ProxySelector.setDefault(new java.net.ProxySelector() {
            @Override
            public List<java.net.Proxy> select(java.net.URI uri) {
                appels.add(uri);
                return List.of(java.net.Proxy.NO_PROXY);
            }

            @Override
            public void connectFailed(java.net.URI uri, java.net.SocketAddress adresse, java.io.IOException e) {
            }
        });
        try {
            CachetPades cachet = new CachetPades(new ClePkcs12(magasin(dossier, base + "/crl", base + "/ocsp"), "secret".toCharArray()),
                    base + "/tsa", HORLOGE);
            byte[] scelle = cachet.scellerPdf(pdf(), "VS-163");
            cachet.renouvelerHorodatage(scelle);
            cachet.signerDetache("contenu".getBytes());
            cachet.signerEmpreinte(MessageDigest.getInstance("SHA-256").digest("contenu".getBytes()));
        } finally {
            java.net.ProxySelector.setDefault(precedent);
        }
        java.net.URI vina = java.net.URI.create(base);
        assertTrue(appels.stream().map(java.net.URI::getPath).toList().containsAll(List.of("/tsa", "/ocsp", "/crl")), appels.toString());
        assertTrue(appels.stream().allMatch(u -> vina.getHost().equals(u.getHost()) && vina.getPort() == u.getPort()),
                "hôtes appelés hors de Vina : " + appels);
    }

    /** VS-132 : le renouvellement ajoute données de validation et nouvel horodatage ; l'échéance est celle du certificat de l'autorité. */
    @Test
    void le_renouvellement_ajoute_un_horodatage_d_archive_et_l_echeance_suit_l_autorite(@TempDir Path dossier) throws Exception {
        CachetPades cachet = new CachetPades(new ClePkcs12(magasin(dossier, base + "/crl", base + "/ocsp"), "secret".toCharArray()), base + "/tsa", HORLOGE);
        byte[] scelle = cachet.scellerPdf(pdf(), "Archive");
        Instant echeance = cachet.echeanceHorodatage(scelle).orElseThrow();
        assertEquals(Instant.ofEpochMilli(4102444800000L), echeance, "fin de validité du certificat de l'autorité d'horodatage");
        byte[] renouvele = cachet.renouvelerHorodatage(scelle);
        assertArrayEquals(scelle, java.util.Arrays.copyOf(renouvele, scelle.length), "mise à jour incrémentale : l'état précédent reste intact");
        try (PDDocument doc = PDDocument.load(renouvele)) {
            List<PDSignature> signatures = doc.getSignatureDictionaries();
            assertEquals(3, signatures.size(), "signature, horodatage d'origine, horodatage d'archive");
            assertEquals(2, signatures.stream().filter(x -> "ETSI.RFC3161".equals(x.getSubFilter())).count());
        }
        assertEquals(echeance, cachet.echeanceHorodatage(renouvele).orElseThrow());
        var rapport = verificateur().pdf(renouvele);
        assertTrue(rapport.integre(), "toujours intègre après renouvellement");
        assertEquals("PAdES-B-LTA", rapport.niveau());

        CachetPades sansAutorite = new CachetPades(new ClePkcs12(magasin(Files.createDirectories(dossier.resolve("b")), base + "/crl"), "secret".toCharArray()), "", HORLOGE);
        byte[] simple = sansAutorite.scellerPdf(pdf(), "x");
        assertTrue(sansAutorite.echeanceHorodatage(simple).isEmpty(), "PAdES-B-B : aucun horodatage, rien à renouveler");
        assertTrue(assertThrows(IllegalStateException.class, () -> sansAutorite.renouvelerHorodatage(simple)).getMessage().contains("Aucune autorité"));
        assertThrows(IllegalStateException.class, () -> cachet.echeanceHorodatage("pas un pdf".getBytes()));
    }

    /**
     * VS-194 : preuve autonome. Une fois l'archive renouvelée, l'autorité, la liste de révocation et l'horodatage sont
     * arrêtés ; le chemin de certification du cachet et celui de l'autorité d'horodatage se valident encore, révocation
     * comprise, avec les seuls certificats et listes du DSS et l'ancre de confiance.
     */
    @Test
    void l_archive_renouvelee_se_valide_hors_ligne_avec_le_seul_dss(@TempDir Path dossier) throws Exception {
        CachetPades cachet = new CachetPades(new ClePkcs12(magasin(dossier, base + "/crl", base + "/ocsp"), "secret".toCharArray()), base + "/tsa", HORLOGE);
        byte[] archive = cachet.renouvelerHorodatage(cachet.scellerPdf(pdf(), "Archive"));
        serveur.stop(0);
        List<X509Certificate> certificats = new java.util.ArrayList<>();
        List<java.security.cert.CRL> listes = new java.util.ArrayList<>();
        java.security.cert.CertificateFactory usine = java.security.cert.CertificateFactory.getInstance("X.509");
        try (PDDocument doc = PDDocument.load(archive)) {
            COSDictionary dss = doc.getDocumentCatalog().getCOSObject().getCOSDictionary(COSName.getPDFName("DSS"));
            for (byte[] c : flux((COSArray) dss.getDictionaryObject(COSName.getPDFName("Certs")))) {
                certificats.add((X509Certificate) usine.generateCertificate(new java.io.ByteArrayInputStream(c)));
            }
            for (byte[] l : flux((COSArray) dss.getDictionaryObject(COSName.getPDFName("CRLs")))) {
                listes.add(usine.generateCRL(new java.io.ByteArrayInputStream(l)));
            }
        }
        java.util.Collection<Object> contenu = new java.util.ArrayList<>(certificats);
        contenu.addAll(listes);
        java.security.cert.PKIXParameters parametres = new java.security.cert.PKIXParameters(java.util.Set.of(new java.security.cert.TrustAnchor(ca, null)));
        parametres.addCertStore(java.security.cert.CertStore.getInstance("Collection", new java.security.cert.CollectionCertStoreParameters(contenu)));
        parametres.setRevocationEnabled(true);
        parametres.setDate(Date.from(HORLOGE.instant().plusSeconds(3_600)));
        java.security.cert.CertPathValidator validateur = java.security.cert.CertPathValidator.getInstance("PKIX");
        for (String sujet : List.of("CN=Cachet IQ", "CN=Autorité d'horodatage")) {
            X509Certificate feuille = certificats.stream().filter(c -> new X500Name(c.getSubjectX500Principal().getName()).equals(new X500Name(sujet))).findFirst().orElseThrow();
            assertDoesNotThrow(() -> validateur.validate(usine.generateCertPath(List.of(feuille)), parametres), sujet + " validé hors ligne");
        }
        assertTrue(verificateur().pdf(archive).surListeDeConfiance(), "le vérificateur reconnaît l'archive sans réseau");
    }

    /** VS-192 : une archive PAdES-B-LTA saine réussit la validation d'ETSI EN 319 102-1, signature et horodatages compris. */
    @Test
    void une_archive_lta_saine_est_total_passed(@TempDir Path dossier) throws Exception {
        CachetPades cachet = new CachetPades(new ClePkcs12(magasin(dossier, base + "/crl", base + "/ocsp"), "secret".toCharArray()), base + "/tsa", HORLOGE);
        var rapport = verificateur().pdf(cachet.scellerPdf(pdf(), "Archive"));
        assertTrue(rapport.signatures().stream().allMatch(s -> "total-passed".equals(s.indication()) && s.sousIndication() == null),
                rapport.toString());
    }

    /**
     * VS-192 : un cachet révoqué avant sa preuve d'existence (jeton de la signature) est indéterminé ; révoqué après,
     * la signature garde sa valeur. Le statut est lu dans les CRL et réponses OCSP du document.
     */
    @Test
    void la_revocation_du_cachet_compte_selon_la_preuve_d_existence(@TempDir Path dossier) throws Exception {
        cachetRevoqueLe = Date.from(Instant.parse("2020-01-01T00:00:00Z"));
        CachetPades avant = new CachetPades(new ClePkcs12(magasin(dossier, base + "/crl", base + "/ocsp"), "secret".toCharArray()), base + "/tsa", HORLOGE);
        var revoque = verificateur().pdf(avant.scellerPdf(pdf(), "Archive")).signatures().get(0);
        assertEquals("indeterminate", revoque.indication(), "même décision que l'oracle EU DSS");
        assertEquals("revoked-no-poe", revoque.sousIndication());

        cachetRevoqueLe = Date.from(Instant.now().plusSeconds(3_600));
        CachetPades apres = new CachetPades(new ClePkcs12(magasin(Files.createDirectories(dossier.resolve("b")), base + "/crl", base + "/ocsp"),
                "secret".toCharArray()), base + "/tsa", HORLOGE);
        assertEquals("total-passed", verificateur().pdf(apres.scellerPdf(pdf(), "Archive")).signatures().get(0).indication(),
                "révoqué après le jeton : la preuve d'existence protège la signature");
    }

    /**
     * VS-192 : corpus soumis à l'oracle (EU DSS, conformite/oracle-dss) — chaque cas, l'ancre, et l'indication rendue par
     * VinaSign pour la signature du cachet. L'oracle compare et n'admet que les écarts motivés de conformite/oracle-dss/ecarts.json.
     */
    @Test
    void le_corpus_de_validation_est_ecrit_pour_l_oracle(@TempDir Path dossier) throws Exception {
        Path corpus = Files.createDirectories(Path.of("target/corpus-validation"));
        Files.writeString(corpus.resolve("ancre.pem"), "-----BEGIN CERTIFICATE-----\n"
                + java.util.Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(ca.getEncoded()) + "\n-----END CERTIFICATE-----\n");
        java.util.Map<String, byte[]> cas = new java.util.LinkedHashMap<>();
        cas.put("lta-sain", sceller(dossier.resolve("a"), null, base + "/tsa"));
        cas.put("lta-revoque-avant-preuve", sceller(dossier.resolve("b"), Instant.parse("2020-01-01T00:00:00Z"), base + "/tsa"));
        cas.put("lta-revoque-apres-preuve", sceller(dossier.resolve("c"), Instant.now().plusSeconds(3_600), base + "/tsa"));
        cas.put("b-b-avec-crl", sceller(dossier.resolve("d"), null, ""));
        byte[] altere = cas.get("b-b-avec-crl").clone();
        int page = new String(altere, java.nio.charset.StandardCharsets.ISO_8859_1).indexOf("/MediaBox [0");
        altere[page + "/MediaBox [0".length()] = '1';
        cas.put("b-b-altere", altere);
        StringBuilder attendu = new StringBuilder("{\n");
        for (var e : cas.entrySet()) {
            Files.write(corpus.resolve(e.getKey() + ".pdf"), e.getValue());
            var s = verificateur().pdf(e.getValue()).signatures().get(0);
            attendu.append("  \"").append(e.getKey()).append("\": {\"indication\": \"").append(s.indication()).append("\", \"sousIndication\": ")
                    .append(s.sousIndication() == null ? "null" : "\"" + s.sousIndication() + "\"").append("},\n");
        }
        Files.writeString(corpus.resolve("vinasign.json"), attendu.substring(0, attendu.length() - 2) + "\n}\n");
        assertEquals(5, cas.size());
        assertTrue(Files.readString(corpus.resolve("vinasign.json")).contains("\"lta-sain\": {\"indication\": \"total-passed\""));
    }

    private byte[] sceller(Path dossier, Instant revocation, String tsa) throws Exception {
        cachetRevoqueLe = revocation == null ? null : Date.from(revocation);
        CachetPades cachet = new CachetPades(new ClePkcs12(magasin(Files.createDirectories(dossier), base + "/crl", base + "/ocsp"),
                "secret".toCharArray()), tsa, HORLOGE);
        return cachet.scellerPdf(pdf(), "Corpus");
    }

    private static List<byte[]> flux(COSArray tableau) throws java.io.IOException {
        List<byte[]> sortie = new java.util.ArrayList<>();
        for (int i = 0; i < tableau.size(); i++) {
            try (var in = ((COSStream) tableau.getObject(i)).createInputStream()) {
                sortie.add(in.readAllBytes());
            }
        }
        return sortie;
    }

    /** Un horodatage de document dont le jeton ne porte pas le certificat de l'autorité : échéance impossible à établir, signalé. */
    @Test
    void un_horodatage_sans_certificat_d_autorite_est_signale() throws Exception {
        KeyPair cleTsa = generateur.generateKeyPair();
        X509Certificate tsa = certificat(new X500Name("CN=Autorité muette"), cleTsa, new X500Name("CN=AC de test"), cleCa, null, true);
        PDSignature horodatage = new PDSignature();
        horodatage.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
        horodatage.setSubFilter(COSName.getPDFName("ETSI.RFC3161"));
        byte[] pdf;
        try (PDDocument doc = PDDocument.load(pdf()); java.io.ByteArrayOutputStream sortie = new java.io.ByteArrayOutputStream()) {
            doc.addSignature(horodatage, contenu -> {
                try {
                    TimeStampTokenGenerator g = new TimeStampTokenGenerator(new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
                            .build(new JcaContentSignerBuilder("SHA256withRSA").build(cleTsa.getPrivate()), tsa),
                            new JcaDigestCalculatorProviderBuilder().build().get(new AlgorithmIdentifier(NISTObjectIdentifiers.id_sha256)),
                            new ASN1ObjectIdentifier("1.2.3.4"));
                    return g.generate(new org.bouncycastle.tsp.TimeStampRequestGenerator().generate(NISTObjectIdentifiers.id_sha256,
                            MessageDigest.getInstance("SHA-256").digest(contenu.readAllBytes())), BigInteger.ONE, new Date()).getEncoded();
                } catch (Exception e) {
                    throw new java.io.IOException(e);
                }
            });
            doc.saveIncremental(sortie);
            pdf = sortie.toByteArray();
        }
        byte[] sansCertificat = pdf;
        assertTrue(assertThrows(IllegalStateException.class, () -> EcheanceHorodatage.de(sansCertificat)).getMessage().contains("certificat"));
    }

    @Test
    void un_point_de_distribution_injoignable_n_empeche_pas_le_scellement(@TempDir Path dossier) throws Exception {
        CachetPades cachet = new CachetPades(new ClePkcs12(magasin(dossier, "http://127.0.0.1:1/crl"), "secret".toCharArray()), "", HORLOGE);
        assertEquals("PAdES-B-B", cachet.niveauPades());
        try (PDDocument doc = PDDocument.load(cachet.scellerPdf(pdf(), "x"))) {
            assertEquals(1, doc.getSignatureDictionaries().size());
            COSDictionary dss = doc.getDocumentCatalog().getCOSObject().getCOSDictionary(COSName.getPDFName("DSS"));
            assertEquals(2, ((COSArray) dss.getDictionaryObject(COSName.getPDFName("Certs"))).size(), "cachet et autorité");
            assertNull(dss.getDictionaryObject(COSName.getPDFName("CRLs")));
        }
    }

    @Test
    void seuls_les_points_de_distribution_http_sont_retenus() throws Exception {
        KeyPair cle = generateur.generateKeyPair();
        X509Certificate c = certificat(new X500Name("CN=x"), cle, new X500Name("CN=AC de test"), cleCa,
                new CRLDistPoint(new DistributionPoint[]{
                        new DistributionPoint(new DistributionPointName(new GeneralNames(new GeneralName[]{
                                new GeneralName(GeneralName.uniformResourceIdentifier, "ldap://annuaire/crl"),
                                new GeneralName(GeneralName.uniformResourceIdentifier, base + "/crl")})), null, null),
                        new DistributionPoint(null, null, null)}), false);
        assertEquals(List.of(base + "/crl"), DonneesValidation.pointsDeDistribution(c));
        X509Certificate autres = certificat(new X500Name("CN=y"), cle, new X500Name("CN=AC de test"), cleCa,
                new CRLDistPoint(new DistributionPoint[]{
                        new DistributionPoint(new DistributionPointName(DistributionPointName.NAME_RELATIVE_TO_CRL_ISSUER,
                                new org.bouncycastle.asn1.x500.RDN(org.bouncycastle.asn1.x500.style.BCStyle.CN, new org.bouncycastle.asn1.DERUTF8String("crl"))), null, null),
                        new DistributionPoint(new DistributionPointName(new GeneralNames(
                                new GeneralName(GeneralName.dNSName, "crl.example"))), null, null)}), false);
        assertEquals(List.of(), DonneesValidation.pointsDeDistribution(autres), "nom relatif et nom DNS ignorés");
        KeyPair cle2 = generateur.generateKeyPair();
        JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(new X500Name("CN=AC de test"), BigInteger.TWO,
                new Date(0), new Date(4102444800000L), new X500Name("CN=z"), cle2.getPublic());
        b.addExtension(Extension.cRLDistributionPoints, false, new org.bouncycastle.asn1.DERUTF8String("pas une liste"));
        X509Certificate illisible = new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(cleCa.getPrivate())));
        assertEquals(List.of(), DonneesValidation.pointsDeDistribution(illisible), "extension illisible : journalisée, ignorée");
        assertEquals(List.of(), DonneesValidation.pointsDeDistribution(ca));
        assertThrows(IllegalStateException.class, () -> DonneesValidation.certificatsDe("pas un cms".getBytes()));
        assertThrows(IllegalStateException.class, () -> new DonneesValidation().completer("pas un pdf".getBytes(), List.of()));
    }

    @Test
    void une_collecte_interrompue_est_signalee(@TempDir Path dossier) throws Exception {
        serveur.createContext("/lente", ex -> {
            try {
                Thread.sleep(3_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            repondre(ex, crl());
        });
        KeyPair cle = generateur.generateKeyPair();
        X509Certificate c = certificat(new X500Name("CN=lent"), cle, new X500Name("CN=AC de test"), cleCa,
                new CRLDistPoint(new DistributionPoint[]{new DistributionPoint(new DistributionPointName(
                        new GeneralNames(new GeneralName(GeneralName.uniformResourceIdentifier, base + "/lente"))), null, null)}), false);
        Thread.currentThread().interrupt();
        try {
            assertTrue(assertThrows(IllegalStateException.class, () -> new DonneesValidation().listesDeRevocation(c)).getMessage().contains("interrompue"));
        } finally {
            Thread.interrupted();
        }
    }

    /** Renouvellement : même titulaire, même autorité → reconnu ; même nom émis ailleurs, ou autre titulaire → refusé. */
    @Test
    void le_cachet_reconnait_son_certificat_renouvele_mais_pas_un_homonyme(@TempDir Path dossier) throws Exception {
        ClePkcs12 cle = new ClePkcs12(magasin(dossier, base + "/crl"), "secret".toCharArray());
        CachetPades cachet = new CachetPades(cle, "", HORLOGE);
        assertTrue(cachet.reconnait(cle.chaine().get(0)));
        X509Certificate renouvele = certificat(new X500Name("CN=Cachet IQ"), generateur.generateKeyPair(), new X500Name("CN=AC de test"), cleCa, null, false);
        assertTrue(cachet.reconnait(renouvele), "renouvelé par la même autorité");
        KeyPair autreAc = generateur.generateKeyPair();
        X509Certificate homonyme = certificat(new X500Name("CN=Cachet IQ"), generateur.generateKeyPair(), new X500Name("CN=AC de test"), autreAc, null, false);
        assertFalse(cachet.reconnait(homonyme), "même nom, autre autorité (signature invalide)");
        X509Certificate autre = certificat(new X500Name("CN=Autre cachet"), generateur.generateKeyPair(), new X500Name("CN=AC de test"), cleCa, null, false);
        assertFalse(cachet.reconnait(autre), "autre titulaire");
        assertFalse(new CachetPades(chaineSeule(cle), "", HORLOGE).reconnait(renouvele),
                "sans l'autorité dans la chaîne, seul le certificat lui-même est reconnu");
    }

    @Test
    void une_chaine_reduite_au_cachet_verse_son_seul_certificat_au_dss(@TempDir Path dossier) throws Exception {
        CachetPades cachet = new CachetPades(chaineSeule(new ClePkcs12(magasin(dossier, "http://127.0.0.1:1/crl"), "secret".toCharArray())), "", HORLOGE);
        try (PDDocument doc = PDDocument.load(cachet.scellerPdf(pdf(), "x"))) {
            COSDictionary dss = doc.getDocumentCatalog().getCOSObject().getCOSDictionary(COSName.getPDFName("DSS"));
            assertEquals(1, ((COSArray) dss.getDictionaryObject(COSName.getPDFName("Certs"))).size());
        }
    }

    @Test
    void un_horodatage_de_document_refuse_fait_echouer_le_scellement(@TempDir Path dossier) throws Exception {
        serveur.createContext("/muet", ex -> {
            ex.sendResponseHeaders(500, -1);
            ex.close();
        });
        CachetPades cachet = new CachetPades(new ClePkcs12(magasin(dossier, base + "/crl"), "secret".toCharArray()), base + "/muet", HORLOGE);
        assertThrows(IllegalStateException.class, () -> cachet.scellerPdf(pdf(), "x"));
    }

    @Test
    void l_autorite_d_horodatage_est_retentee_une_fois_et_ses_refus_sont_signales() throws Exception {
        KeyPair cleTsa = generateur.generateKeyPair();
        X509Certificate tsa = certificat(new X500Name("CN=Autorité d'horodatage"), cleTsa, new X500Name("CN=AC de test"), cleCa, null, true);
        java.util.concurrent.atomic.AtomicInteger appels = new java.util.concurrent.atomic.AtomicInteger();
        serveur.createContext("/tsa-coupure", ex -> {
            if (appels.incrementAndGet() == 1) {
                ex.close();
                return;
            }
            repondre(ex, jeton(ex.getRequestBody().readAllBytes(), cleTsa, tsa));
        });
        serveur.createContext("/tsa-rejet", ex -> repondre(ex, rejet()));
        byte[] empreinte = MessageDigest.getInstance("SHA-256").digest("document".getBytes());
        assertNotNull(new AutoriteHorodatage(base + "/tsa-coupure", HORLOGE).jeton(empreinte), "coupure passagère : retentée");
        assertEquals(2, appels.get());
        assertTrue(assertThrows(IllegalStateException.class, () -> new AutoriteHorodatage(base + "/tsa-rejet", HORLOGE).jeton(empreinte)).getMessage()
                .contains("refusé"));
        assertTrue(assertThrows(IllegalStateException.class, () -> new AutoriteHorodatage("http://127.0.0.1:1/tsa", HORLOGE).jeton(empreinte)).getMessage()
                .contains("injoignable"));
        Thread.currentThread().interrupt();
        try {
            assertTrue(assertThrows(IllegalStateException.class, () -> new AutoriteHorodatage(base + "/tsa", HORLOGE).jeton(empreinte)).getMessage()
                    .contains("interrompu"));
        } finally {
            Thread.interrupted();
        }
    }

    private static byte[] rejet() {
        try {
            return new TimeStampResponseGenerator(null, TSPAlgorithms.ALLOWED).generateRejectedResponse(new Exception("politique inconnue")).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Path magasin(Path dossier, String crl) throws Exception {
        return magasin(dossier, crl, null);
    }

    /** Cachet émis par l'AC de test : point de distribution de la liste et, si fourni, répondeur OCSP annoncé. */
    private Path magasin(Path dossier, String crl, String ocsp) throws Exception {
        KeyPair cle = generateur.generateKeyPair();
        CRLDistPoint cdp = new CRLDistPoint(new DistributionPoint[]{new DistributionPoint(new DistributionPointName(
                new GeneralNames(new GeneralName(GeneralName.uniformResourceIdentifier, crl))), null, null)});
        dernierCachet = BigInteger.valueOf(System.nanoTime());
        JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(new X500Name("CN=AC de test"), dernierCachet,
                new Date(0), new Date(4102444800000L), new X500Name("CN=Cachet IQ"), cle.getPublic());
        b.addExtension(Extension.cRLDistributionPoints, false, cdp);
        if (ocsp != null) {
            b.addExtension(Extension.authorityInfoAccess, false, new org.bouncycastle.asn1.x509.AuthorityInformationAccess(new org.bouncycastle.asn1.x509.AccessDescription[]{
                    new org.bouncycastle.asn1.x509.AccessDescription(org.bouncycastle.asn1.x509.AccessDescription.id_ad_caIssuers,
                            new GeneralName(GeneralName.uniformResourceIdentifier, base + "/ac.cer")),
                    new org.bouncycastle.asn1.x509.AccessDescription(org.bouncycastle.asn1.x509.AccessDescription.id_ad_ocsp,
                            new GeneralName(GeneralName.dNSName, "ocsp.example")),
                    new org.bouncycastle.asn1.x509.AccessDescription(org.bouncycastle.asn1.x509.AccessDescription.id_ad_ocsp,
                            new GeneralName(GeneralName.uniformResourceIdentifier, "ldap://annuaire/ocsp")),
                    new org.bouncycastle.asn1.x509.AccessDescription(org.bouncycastle.asn1.x509.AccessDescription.id_ad_ocsp,
                            new GeneralName(GeneralName.uniformResourceIdentifier, ocsp))}));
        }
        X509Certificate cert = new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(cleCa.getPrivate())));
        Path p = dossier.resolve("cachet.p12");
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry("cachet", cle.getPrivate(), "secret".toCharArray(), new X509Certificate[]{cert, ca});
        try (OutputStream out = Files.newOutputStream(p)) {
            ks.store(out, "secret".toCharArray());
        }
        return p;
    }

    private byte[] crl() {
        try {
            X509v2CRLBuilder b = new X509v2CRLBuilder(new X500Name("CN=AC de test"), Date.from(HORLOGE.instant()));
            b.setNextUpdate(Date.from(HORLOGE.instant().plusSeconds(86_400)));
            if (cachetRevoqueLe != null) {
                b.addCRLEntry(dernierCachet, cachetRevoqueLe, org.bouncycastle.asn1.x509.CRLReason.keyCompromise);
            }
            return new JcaX509CRLConverter().getCRL(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(cleCa.getPrivate()))).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Répondeur OCSP de l'AC (RFC 6960) : statut « bon » pour chaque certificat demandé, réponse signée par l'AC. */
    private byte[] ocsp(byte[] requete) {
        try {
            var req = new org.bouncycastle.cert.ocsp.OCSPReq(requete);
            var b = new org.bouncycastle.cert.ocsp.jcajce.JcaBasicOCSPRespBuilder(ca.getPublicKey(),
                    new JcaDigestCalculatorProviderBuilder().build().get(org.bouncycastle.cert.ocsp.CertificateID.HASH_SHA1));
            for (var r : req.getRequestList()) {
                b.addResponse(r.getCertID(), cachetRevoqueLe != null && r.getCertID().getSerialNumber().equals(dernierCachet)
                        ? new org.bouncycastle.cert.ocsp.RevokedStatus(cachetRevoqueLe, org.bouncycastle.asn1.x509.CRLReason.keyCompromise)
                        : org.bouncycastle.cert.ocsp.CertificateStatus.GOOD);
            }
            var basic = b.build(new JcaContentSignerBuilder("SHA256withRSA").build(cleCa.getPrivate()),
                    new org.bouncycastle.cert.X509CertificateHolder[]{new org.bouncycastle.cert.jcajce.JcaX509CertificateHolder(ca)}, new Date());
            return new org.bouncycastle.cert.ocsp.OCSPRespBuilder().build(org.bouncycastle.cert.ocsp.OCSPRespBuilder.SUCCESSFUL, basic).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void un_repondeur_ocsp_qui_refuse_ou_illisible_n_empeche_pas_le_scellement(@TempDir Path dossier) throws Exception {
        CachetPades cachet = new CachetPades(new ClePkcs12(magasin(dossier, base + "/crl", base + "/ocsp-refus"), "secret".toCharArray()), "", HORLOGE);
        try (PDDocument doc = PDDocument.load(cachet.scellerPdf(pdf(), "x"))) {
            COSDictionary dss = doc.getDocumentCatalog().getCOSObject().getCOSDictionary(COSName.getPDFName("DSS"));
            assertNull(dss.getDictionaryObject(COSName.getPDFName("OCSPs")), "réponse non concluante écartée");
            assertEquals(1, ((COSArray) dss.getDictionaryObject(COSName.getPDFName("CRLs"))).size(), "la liste reste disponible");
        }
        KeyPair cle = generateur.generateKeyPair();
        JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(new X500Name("CN=AC de test"), BigInteger.TEN,
                new Date(0), new Date(4102444800000L), new X500Name("CN=aia"), cle.getPublic());
        b.addExtension(Extension.authorityInfoAccess, false, new org.bouncycastle.asn1.DERUTF8String("illisible"));
        X509Certificate illisible = new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(cleCa.getPrivate())));
        assertEquals(List.of(), DonneesValidation.repondeurs(illisible));
        assertEquals(List.of(), DonneesValidation.repondeurs(ca), "sans accès aux informations de l'autorité");
        assertEquals(List.of(), new DonneesValidation().reponsesOcsp(illisible, List.of(illisible)), "émetteur inconnu : aucune requête");
    }

    @Test
    void une_collecte_ocsp_interrompue_est_signalee(@TempDir Path dossier) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (var in = Files.newInputStream(magasin(dossier, base + "/crl", base + "/ocsp"))) {
            ks.load(in, "secret".toCharArray());
        }
        X509Certificate cachet = (X509Certificate) ks.getCertificate("cachet");
        Thread.currentThread().interrupt();
        try {
            assertTrue(assertThrows(IllegalStateException.class, () -> new DonneesValidation().reponsesOcsp(cachet, List.of(cachet, ca)))
                    .getMessage().contains("interrompue"));
        } finally {
            Thread.interrupted();
        }
    }

    private static byte[] jeton(byte[] requete, KeyPair cle, X509Certificate cert) {
        try {
            TimeStampTokenGenerator g = new TimeStampTokenGenerator(new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
                    .build(new JcaContentSignerBuilder("SHA256withRSA").build(cle.getPrivate()), cert),
                    new JcaDigestCalculatorProviderBuilder().build().get(new AlgorithmIdentifier(NISTObjectIdentifiers.id_sha256)),
                    new ASN1ObjectIdentifier("1.2.3.4"));
            g.addCertificates(new JcaCertStore(List.of(cert)));
            return new TimeStampResponseGenerator(g, TSPAlgorithms.ALLOWED)
                    .generate(new TimeStampRequest(requete), BigInteger.ONE, new Date()).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void repondre(com.sun.net.httpserver.HttpExchange ex, byte[] corps) throws java.io.IOException {
        ex.sendResponseHeaders(200, corps.length);
        ex.getResponseBody().write(corps);
        ex.close();
    }

    private static byte[] pdf() throws Exception {
        try (PDDocument doc = new PDDocument(); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static List<String> sujets(COSArray certs) throws Exception {
        List<String> sujets = new ArrayList<>();
        CertificateFactory f = CertificateFactory.getInstance("X.509");
        for (int i = 0; i < certs.size(); i++) {
            try (var in = ((COSStream) certs.getObject(i)).createInputStream()) {
                sujets.add(((X509Certificate) f.generateCertificate(new ByteArrayInputStream(in.readAllBytes()))).getSubjectX500Principal().getName());
            }
        }
        return sujets;
    }

    private static X509Certificate certificat(X500Name sujet, KeyPair cle, X500Name emetteur, KeyPair cleEmetteur,
                                              CRLDistPoint cdp, boolean horodatage) throws Exception {
        JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(emetteur, BigInteger.valueOf(System.nanoTime()),
                new Date(0), new Date(4102444800000L), sujet, cle.getPublic());
        b.addExtension(Extension.basicConstraints, true, new BasicConstraints(sujet.equals(emetteur)));
        if (cdp != null) {
            b.addExtension(Extension.cRLDistributionPoints, false, cdp);
        }
        if (horodatage) {
            b.addExtension(Extension.extendedKeyUsage, true, new ExtendedKeyUsage(KeyPurposeId.id_kp_timeStamping));
        }
        return new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(cleEmetteur.getPrivate())));
    }

    private static KeyPairGenerator cles() {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048);
            return g;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** La même clé, présentée avec son seul certificat (sans autorité intermédiaire). */
    private static ca.vinaitsolution.vinasign.signature.application.port.CleDeSignature chaineSeule(ClePkcs12 cle) {
        return new ca.vinaitsolution.vinasign.signature.application.port.CleDeSignature() {
            @Override
            public byte[] signerEmpreinte(byte[] sha256) {
                return cle.signerEmpreinte(sha256);
            }

            @Override
            public ca.vinaitsolution.vinasign.signature.domain.AlgorithmeSignature algorithme() {
                return cle.algorithme();
            }

            @Override
            public java.util.List<X509Certificate> chaine() {
                return java.util.List.of(cle.chaine().get(0));
            }
        };
    }
}
