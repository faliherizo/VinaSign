package ca.vinaitsolution.vinasign.signature;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest.Application;
import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import ca.vinaitsolution.vinasign.support.ReferentielsSql;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.oiw.OIWObjectIdentifiers;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.bouncycastle.tsp.TSPAlgorithms;
import org.bouncycastle.tsp.TimeStampRequest;
import org.bouncycastle.tsp.TimeStampResponseGenerator;
import org.bouncycastle.tsp.TimeStampToken;
import org.bouncycastle.tsp.TimeStampTokenGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseDataSource;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * VS-165 — horodatage des documents des applications clientes : seule l'empreinte transite, le jeton RFC 3161 rendu
 * porte cette empreinte, chaque jeton est compté par organisation et par mois (RLS), le quota du plan est appliqué
 * même sous des demandes simultanées, et une autorité indisponible ne consomme pas le quota.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresDeTest.class, ApplicationsDeTest.class, ReferentielsSql.class})
class HorodatageApiTest {

    private static final String RACINE = "/api/v1/timestamps";
    private static final AtomicInteger DEMANDES_TSA = new AtomicInteger();
    private static final AtomicBoolean TSA_EN_PANNE = new AtomicBoolean();

    @DynamicPropertySource
    static void configuration(DynamicPropertyRegistry r) throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair cle = g.generateKeyPair();
        JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(new X500Name("CN=TSA d'essai"), BigInteger.ONE, new Date(0),
                new Date(4102444800000L), new X500Name("CN=TSA d'essai"), cle.getPublic());
        b.addExtension(Extension.extendedKeyUsage, true, new ExtendedKeyUsage(KeyPurposeId.id_kp_timeStamping));
        X509Certificate certificat = new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(cle.getPrivate())));
        HttpServer tsa = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        tsa.createContext("/tsa", ex -> repondre(ex, cle, certificat));
        tsa.start();
        r.add("vinasign.cachet.url-horodatage", () -> "http://127.0.0.1:" + tsa.getAddress().getPort() + "/tsa");
    }

    private static void repondre(HttpExchange ex, KeyPair cle, X509Certificate certificat) throws java.io.IOException {
        DEMANDES_TSA.incrementAndGet();
        if (TSA_EN_PANNE.get()) {
            ex.sendResponseHeaders(503, -1);
            ex.close();
            return;
        }
        try {
            TimeStampRequest requete = new TimeStampRequest(ex.getRequestBody().readAllBytes());
            TimeStampTokenGenerator gen = new TimeStampTokenGenerator(new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
                    .build(new JcaContentSignerBuilder("SHA256withRSA").build(cle.getPrivate()), certificat),
                    new JcaDigestCalculatorProviderBuilder().build().get(new AlgorithmIdentifier(OIWObjectIdentifiers.idSHA1)),
                    new ASN1ObjectIdentifier("1.2.3.4"));
            gen.addCertificates(new JcaCertStore(List.of(certificat)));
            byte[] reponse = new TimeStampResponseGenerator(gen, TSPAlgorithms.ALLOWED)
                    .generate(requete, BigInteger.valueOf(DEMANDES_TSA.get() + 4096L), new Date()).getEncoded();
            ex.sendResponseHeaders(200, reponse.length);
            ex.getResponseBody().write(reponse);
        } catch (Exception e) {
            ex.sendResponseHeaders(500, -1);
        } finally {
            ex.close();
        }
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ApplicationsDeTest applications;
    @Autowired ReferentielsSql referentiels;
    @Autowired @LiquibaseDataSource DataSource proprietaire;

    private Application app;

    @BeforeEach
    void application() {
        TSA_EN_PANNE.set(false);
        app = applications.enregistrer("horodatage");
    }

    private static JwtRequestPostProcessor jeton(Application a, String... portees) {
        return jwt().jwt(j -> j.subject(a.clientId()).claim("org", a.organisation().toString()).claim("client_id", a.clientId()))
                .authorities(java.util.Arrays.stream(portees).<GrantedAuthority>map(p -> new SimpleGrantedAuthority("SCOPE_" + p)).toList());
    }

    private static JwtRequestPostProcessor administrateur(UUID organisation) {
        return jwt().jwt(j -> j.subject("admin-" + organisation).claim("org", organisation.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"));
    }

    private static String empreinte(String document) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(document.getBytes(StandardCharsets.UTF_8)));
    }

    private MockHttpServletResponse horodater(JwtRequestPostProcessor qui, String sha256) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(RACINE).with(qui).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("sha256", sha256)))).andReturn().getResponse();
    }

    private MockHttpServletResponse usage(JwtRequestPostProcessor qui, String mois) throws Exception {
        var requete = MockMvcRequestBuilders.get(RACINE + "/usage").with(qui);
        return mvc.perform(mois == null ? requete : requete.param("mois", mois)).andReturn().getResponse();
    }

    private JsonNode corps(MockHttpServletResponse r) throws Exception {
        return json.readTree(r.getContentAsString(StandardCharsets.UTF_8));
    }

    private String type(MockHttpServletResponse r) throws Exception {
        String t = corps(r).path("type").asString();
        return t.substring(t.lastIndexOf('/') + 1);
    }

    private static String moisCourant() {
        return YearMonth.now(ZoneOffset.UTC).toString();
    }

    private void quota(UUID organisation, String horodatagesParMois) {
        String plan = "plan-horodatage-" + UUID.randomUUID();
        referentiels.ajouterValeurOrganisation("plan", organisation, new ValeurReferentiel(new CodeReferentiel(plan),
                Libelles.de(Map.of("fr", "Quota d'horodatage d'essai")), 9, Map.of("requetesParMinute", "1000", "horodatagesParMois", horodatagesParMois), true));
        new JdbcTemplate(proprietaire).update("UPDATE organisation SET plan = ? WHERE id = ?", plan, organisation);
    }

    @Test
    void le_jeton_rendu_atteste_l_empreinte_transmise_et_compte_dans_l_usage_du_mois() throws Exception {
        String sha256 = empreinte("contrat " + UUID.randomUUID());
        MockHttpServletResponse r = horodater(jeton(app, "horodatage"), sha256);
        assertEquals(200, r.getStatus(), r.getContentAsString());
        JsonNode rendu = corps(r);
        TimeStampToken jeton = new TimeStampToken(new CMSSignedData(Base64.getDecoder().decode(rendu.get("jeton").asString())));
        assertEquals(sha256, HexFormat.of().formatHex(jeton.getTimeStampInfo().getMessageImprintDigest()));
        assertEquals(TSPAlgorithms.SHA256, jeton.getTimeStampInfo().getMessageImprintAlgOID());
        assertEquals(jeton.getTimeStampInfo().getSerialNumber().toString(16), rendu.get("numeroSerie").asString());
        assertEquals(jeton.getTimeStampInfo().getGenTime().toInstant().toString(), java.time.Instant.parse(rendu.get("horodatage").asString()).toString());

        JsonNode u = corps(usage(jeton(app, "horodatage"), null));
        assertEquals(moisCourant(), u.get("mois").asString());
        assertEquals(1, u.get("horodatages").asLong());
        assertTrue(u.get("quota").asLong() > 0, "le plan par défaut porte un quota");
        assertEquals(1, corps(usage(administrateur(app.organisation()), moisCourant())).get("horodatages").asLong(),
                "l'administrateur de l'organisation consulte le même usage");
    }

    @Test
    void l_usage_est_ventile_par_application_avec_son_nom_et_son_dernier_appel() throws Exception {
        Application seconde = applications.enregistrer(app.organisation(), "horodatage");
        java.time.Instant avant = java.time.Instant.now().minusSeconds(1);
        assertEquals(200, horodater(jeton(app, "horodatage"), empreinte("v1")).getStatus());
        assertEquals(200, horodater(jeton(app, "horodatage"), empreinte("v2")).getStatus());
        assertEquals(200, horodater(jeton(seconde, "horodatage"), empreinte("v3")).getStatus());
        JsonNode u = corps(usage(administrateur(app.organisation()), null));
        assertEquals(3, u.get("horodatages").asLong());
        JsonNode ventilation = u.get("applications");
        assertEquals(2, ventilation.size());
        assertEquals(app.clientId(), ventilation.get(0).get("client").asString(), "la plus consommatrice d'abord");
        assertEquals("Application " + app.clientId(), ventilation.get(0).get("nom").asString());
        assertEquals(2, ventilation.get(0).get("horodatages").asLong());
        assertTrue(java.time.Instant.parse(ventilation.get(0).get("dernierAppel").asString()).isAfter(avant));
        assertEquals(seconde.clientId(), ventilation.get(1).get("client").asString());
        assertEquals(1, ventilation.get(1).get("horodatages").asLong());

        Application ailleurs = applications.enregistrer("horodatage");
        assertEquals(0, corps(usage(administrateur(ailleurs.organisation()), null)).get("applications").size(),
                "la ventilation d'une organisation n'est jamais lue par une autre (RLS)");
        assertEquals(0, corps(usage(jeton(app, "horodatage"), YearMonth.now(ZoneOffset.UTC).minusMonths(1).toString()))
                .get("applications").size());
    }

    @Test
    void l_usage_est_propre_a_chaque_organisation_et_a_chaque_mois() throws Exception {
        Application autre = applications.enregistrer("horodatage");
        assertEquals(200, horodater(jeton(app, "horodatage"), empreinte("a")).getStatus());
        assertEquals(0, corps(usage(jeton(autre, "horodatage"), null)).get("horodatages").asLong());
        assertEquals(0, corps(usage(jeton(autre, "horodatage"), null)).get("applications").size());
        assertEquals(0, corps(usage(jeton(app, "horodatage"), YearMonth.now(ZoneOffset.UTC).minusMonths(1).toString())).get("horodatages").asLong());
    }

    @Test
    void une_empreinte_ou_un_mois_mal_formes_sont_refuses() throws Exception {
        int avant = DEMANDES_TSA.get();
        for (String invalide : new String[] {"", "ab".repeat(31), "zz".repeat(32), "ab".repeat(33)}) {
            assertEquals(400, horodater(jeton(app, "horodatage"), invalide).getStatus(), invalide);
        }
        assertEquals(avant, DEMANDES_TSA.get(), "aucune demande invalide n'atteint l'autorité");
        assertEquals(400, usage(jeton(app, "horodatage"), "2026-1").getStatus());
    }

    @Test
    void la_portee_horodatage_est_exigee_pour_horodater() throws Exception {
        assertEquals(403, horodater(jeton(app, "enveloppes-creer"), empreinte("b")).getStatus());
        assertEquals(403, horodater(administrateur(app.organisation()), empreinte("b")).getStatus());
        assertEquals(403, usage(jeton(app, "enveloppes-lire"), null).getStatus());
        assertEquals(401, mvc.perform(MockMvcRequestBuilders.post(RACINE).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sha256\":\"" + empreinte("b") + "\"}")).andReturn().getResponse().getStatus());
    }

    @Test
    void le_quota_du_plan_est_applique_meme_sous_des_demandes_simultanees() throws Exception {
        quota(app.organisation(), "3");
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Integer>> demandes = new java.util.ArrayList<>();
            for (int i = 0; i < 8; i++) {
                String sha256 = empreinte("simultane " + i);
                demandes.add(() -> horodater(jeton(app, "horodatage"), sha256).getStatus());
            }
            List<Integer> statuts = new java.util.ArrayList<>();
            for (Future<Integer> f : pool.invokeAll(demandes)) {
                statuts.add(f.get());
            }
            assertEquals(3, statuts.stream().filter(s -> s == 200).count(), statuts.toString());
            assertEquals(5, statuts.stream().filter(s -> s == 403).count(), statuts.toString());
        } finally {
            pool.shutdown();
        }
        MockHttpServletResponse refus = horodater(jeton(app, "horodatage"), empreinte("au-dela"));
        assertEquals("quota-horodatages-atteint", type(refus));
        JsonNode u = corps(usage(jeton(app, "horodatage"), null));
        assertEquals(3, u.get("horodatages").asLong());
        assertEquals(3, u.get("quota").asLong());
    }

    @Test
    void une_autorite_indisponible_rend_503_sans_consommer_le_quota_ni_divulguer_d_adresse() throws Exception {
        TSA_EN_PANNE.set(true);
        MockHttpServletResponse r = horodater(jeton(app, "horodatage"), empreinte("panne"));
        assertEquals(503, r.getStatus());
        assertEquals("horodatage-indisponible", type(r));
        assertFalse(r.getContentAsString().contains("127.0.0.1"), "aucune adresse interne dans la réponse");
        assertEquals(0, corps(usage(jeton(app, "horodatage"), null)).get("horodatages").asLong());
    }

    @Test
    void le_plan_sans_quota_d_horodatage_n_impose_aucune_limite() throws Exception {
        String plan = "plan-libre-" + UUID.randomUUID();
        referentiels.ajouterValeurOrganisation("plan", app.organisation(), new ValeurReferentiel(new CodeReferentiel(plan),
                Libelles.de(Map.of("fr", "Sans quota")), 9, Map.of("requetesParMinute", "1000"), true));
        new JdbcTemplate(proprietaire).update("UPDATE organisation SET plan = ? WHERE id = ?", plan, app.organisation());
        assertEquals(200, horodater(jeton(app, "horodatage"), empreinte("libre")).getStatus());
        JsonNode quota = corps(usage(jeton(app, "horodatage"), null)).path("quota");
        assertTrue(quota.isMissingNode() || quota.isNull(), "sans limite : aucun quota annoncé");
    }
}
