package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import ca.vinaitsolution.vinasign.signature.application.port.Horodatage;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest.Application;
import ca.vinaitsolution.vinasign.support.ReferentielsSql;
import io.cucumber.java.Before;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.oiw.OIWObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.bouncycastle.tsp.TSPAlgorithms;
import org.bouncycastle.tsp.TimeStampToken;
import org.bouncycastle.tsp.TimeStampTokenGenerator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseDataSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Horodatage d'empreinte par une application cliente (HorodaterEmpreinte, VS-165). L'autorité d'essai émet de vrais
 * jetons RFC 3161 ; elle remplace les autorités configurées pour ce seul cas d'usage, le cachet de la plateforme restant
 * sans horodatage dans les autres scénarios.
 */
public class EtapesSignatureHorodatage {

    /** Autorité d'horodatage d'essai : clé éphémère, jetons signés, panne simulable. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Autorite {

        static final AtomicBoolean EN_PANNE = new AtomicBoolean();
        private static final AtomicLong NUMEROS = new AtomicLong(0x1000);

        @Bean
        @Primary
        Horodatage horodatageDEssai() throws Exception {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048);
            KeyPair cle = g.generateKeyPair();
            JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(new X500Name("CN=VinaSign Time d'essai"), BigInteger.ONE,
                    new Date(0), new Date(4102444800000L), new X500Name("CN=VinaSign Time d'essai"), cle.getPublic());
            b.addExtension(Extension.extendedKeyUsage, true, new ExtendedKeyUsage(KeyPurposeId.id_kp_timeStamping));
            X509Certificate certificat = new JcaX509CertificateConverter()
                    .getCertificate(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(cle.getPrivate())));
            TimeStampTokenGenerator generateur = new TimeStampTokenGenerator(new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
                    .build(new JcaContentSignerBuilder("SHA256withRSA").build(cle.getPrivate()), certificat),
                    new JcaDigestCalculatorProviderBuilder().build().get(new AlgorithmIdentifier(OIWObjectIdentifiers.idSHA1)),
                    new ASN1ObjectIdentifier("1.2.3.4"));
            generateur.addCertificates(new JcaCertStore(List.of(certificat)));
            return empreinte -> {
                if (EN_PANNE.get()) {
                    throw new IllegalStateException("Autorité d'horodatage indisponible.");
                }
                try {
                    TimeStampToken jeton = generateur.generate(new org.bouncycastle.tsp.TimeStampRequestGenerator()
                            .generate(TSPAlgorithms.SHA256, empreinte), BigInteger.valueOf(NUMEROS.incrementAndGet()), new Date());
                    return new Horodatage.Jeton(jeton.getEncoded(), jeton.getTimeStampInfo().getGenTime().toInstant(),
                            jeton.getTimeStampInfo().getSerialNumber().toString(16));
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
        }
    }

    @Autowired
    Api api;

    @Autowired
    tools.jackson.databind.ObjectMapper json;

    @Autowired
    ApplicationsDeTest applications;

    @Autowired
    ReferentielsSql referentiels;

    @Autowired
    @LiquibaseDataSource
    DataSource proprietaire;

    private final Map<String, Application> horodateurs = new java.util.HashMap<>();
    private String empreinte;

    @Before
    public void autoriteDisponible() {
        Autorite.EN_PANNE.set(false);
    }

    @Etantdonné("{string}, une application qui fait horodater des empreintes")
    public void application(String nom) {
        horodateurs.put(nom, applications.enregistrer("horodatage"));
    }

    @Etantdonné("l'application conserve chez elle un document à horodater")
    public void documentLocal() throws Exception {
        byte[] document = ("Dossier archivé " + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8);
        empreinte = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(document));
    }

    @Etantdonné("le plan de {string} qui autorise {int} horodatage par mois")
    public void quota(String nom, int quota) {
        UUID organisation = horodateurs.get(nom).organisation();
        String plan = "plan-bdd-horodatage-" + UUID.randomUUID();
        referentiels.ajouterValeurOrganisation("plan", organisation, new ValeurReferentiel(new CodeReferentiel(plan),
                Libelles.de(Map.of("fr", "Plan d'essai")), 9, Map.of("requetesParMinute", "1000", "horodatagesParMois", String.valueOf(quota)), true));
        new JdbcTemplate(proprietaire).update("UPDATE organisation SET plan = ? WHERE id = ?", plan, organisation);
    }

    @Etantdonné("une autorité d'horodatage indisponible")
    public void enPanne() {
        Autorite.EN_PANNE.set(true);
    }

    private org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor jeton(String nom, String portee) {
        Application a = horodateurs.get(nom);
        return jwt().jwt(j -> j.subject(a.clientId()).claim("org", a.organisation().toString()).claim("client_id", a.clientId()))
                .authorities(new SimpleGrantedAuthority("SCOPE_" + portee));
    }

    private void horodater(String nom, String portee) throws Exception {
        api.executer(post("/api/v1/timestamps").with(jeton(nom, portee)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("sha256", empreinte))));
    }

    @Quand("{string} fait horodater l'empreinte de son document")
    public void horodaterEmpreinte(String nom) throws Exception {
        horodater(nom, "horodatage");
    }

    @Etantdonné("{string} a fait horodater l'empreinte de son document")
    public void empreinteHorodatee(String nom) throws Exception {
        horodaterEmpreinte(nom);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
    }

    @Quand("{string} fait horodater l'empreinte de son document avec un jeton sans la portée d'horodatage")
    public void sansPortee(String nom) throws Exception {
        horodater(nom, "empreintes-signer");
    }

    @Alors("le jeton RFC 3161 rendu atteste l'empreinte SHA-256 du document")
    public void jetonAtteste() throws Exception {
        TimeStampToken jeton = new TimeStampToken(new CMSSignedData(Base64.getDecoder().decode(api.corps().get("jeton").asString())));
        assertThat(HexFormat.of().formatHex(jeton.getTimeStampInfo().getMessageImprintDigest())).isEqualTo(empreinte);
        assertThat(api.corps().get("numeroSerie").asString()).isEqualTo(jeton.getTimeStampInfo().getSerialNumber().toString(16));
    }

    @Alors("le problème rendu est de type {string}")
    public void typeProbleme(String type) throws Exception {
        assertThat(api.corps().get("type").asString()).endsWith("/" + type);
    }

    @Quand("l'administrateur de l'organisation de {string} consulte l'usage d'horodatage du mois")
    public void usageAdministrateur(String nom) throws Exception {
        UUID organisation = horodateurs.get(nom).organisation();
        api.executer(get("/api/v1/timestamps/usage").with(jwt().jwt(j -> j.subject("admin-" + organisation)
                .claim("org", organisation.toString())).authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"))));
    }

    @Alors("l'usage attribue {int} horodatage à {string}, sous son nom, avec l'instant de son dernier appel")
    public void ventilation(int attendu, String nom) throws Exception {
        Application a = horodateurs.get(nom);
        var applications = api.corps().get("applications");
        assertThat(applications.size()).isEqualTo(1);
        assertThat(applications.get(0).get("client").asString()).isEqualTo(a.clientId());
        assertThat(applications.get(0).get("nom").asString()).isEqualTo("Application " + a.clientId());
        assertThat(applications.get(0).get("horodatages").asLong()).isEqualTo(attendu);
        assertThat(java.time.Instant.parse(applications.get(0).get("dernierAppel").asString())).isBeforeOrEqualTo(java.time.Instant.now());
    }

    @Alors("l'usage du mois de {string} compte {int} horodatage")
    public void usage(String nom, int attendu) throws Exception {
        api.executer(get("/api/v1/timestamps/usage").with(jeton(nom, "horodatage")));
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(api.corps().get("horodatages").asLong()).isEqualTo(attendu);
    }
}
