package ca.vinaitsolution.vinasign.confiance;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.commun.domain.EvenementMetier;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.DemanderCachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.SuivreCachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetDevance;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.EtatCachet;
import ca.vinaitsolution.vinasign.confiance.domain.SujetCachet;
import ca.vinaitsolution.vinasign.signature.cle.JetonSoftHsm;
import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import ca.vinaitsolution.vinasign.support.ReferentielsSql;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.FileInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.Provider;
import java.security.Security;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseDataSource;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * VS-171 — de bout en bout dans la plateforme : l'organisation vérifiée a son cachet demandé, sa clé générée dans le
 * module (SoftHSM2), sa demande PKCS#10 déposée en mTLS à l'autorité d'enregistrement ; approuvé, le certificat est
 * installé auprès de la clé et renouvelé avant l'échéance ; refusé, il est signalé. La tâche planifiée est espacée d'un
 * jour : l'essai déclenche chaque passage.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({PostgresDeTest.class, ReferentielsSql.class})
@TestPropertySource(properties = {"vinasign.confiance.cachets.actif=true", "vinasign.confiance.cachets.intervalle=P1D",
        "vinasign.inscription.mode=bac-a-sable"})
class CachetsOrganisationIntegreTest {

    private static final Pattern JETON = Pattern.compile("jeton=([A-Za-z0-9_-]+)");
    private static AutoriteEnregistrementDEssai autorite;
    private static Path module;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired @LiquibaseDataSource DataSource proprietaire;
    @Autowired SuivreCachetsOrganisation suivi;
    @Autowired DemanderCachetOrganisation demander;
    @Autowired CachetsOrganisation cachets;
    @Autowired MeterRegistry metriques;
    @Autowired ca.vinaitsolution.vinasign.confiance.infrastructure.CachetsOrganisationConfiguration.CachetsProprietes proprietes;

    @DynamicPropertySource
    static void proprietes(DynamicPropertyRegistry r) throws Exception {
        autorite = new AutoriteEnregistrementDEssai(Files.createTempDirectory("vs171-"));
        module = JetonSoftHsm.module("cachets-org", true, false);
        String paquet = "spring.ssl.bundle.jks.confiance-essai.";
        r.add("vinasign.confiance.cachets.url", autorite::url);
        r.add("vinasign.confiance.cachets.paquet-ssl", () -> "confiance-essai");
        r.add(paquet + "keystore.location", () -> "file:" + autorite.magasinClient);
        r.add(paquet + "keystore.password", () -> AutoriteEnregistrementDEssai.MOT_DE_PASSE);
        r.add(paquet + "keystore.type", () -> "PKCS12");
        r.add(paquet + "key.password", () -> AutoriteEnregistrementDEssai.MOT_DE_PASSE);
        r.add(paquet + "truststore.location", () -> "file:" + autorite.magasinConfiance);
        r.add(paquet + "truststore.password", () -> AutoriteEnregistrementDEssai.MOT_DE_PASSE);
        r.add(paquet + "truststore.type", () -> "PKCS12");
        r.add("vinasign.confiance.cachets.module-pkcs11", module::toString);
        r.add("vinasign.confiance.cachets.pin", () -> JetonSoftHsm.PIN);
    }

    @AfterAll
    static void arreter() {
        autorite.arreter();
    }

    private JdbcTemplate base() {
        return new JdbcTemplate(proprietaire);
    }

    private Map<String, Object> ligne(UUID organisation) {
        return base().queryForMap("SELECT * FROM cachet_organisation WHERE organisation = ? ORDER BY cree_le DESC LIMIT 1", organisation);
    }

    private String etat(UUID cachet) {
        return base().queryForObject("SELECT etat FROM cachet_organisation WHERE id = ?", String.class, cachet);
    }

    private double alertes(String nature) {
        return metriques.counter("vinasign.cachets.alertes", "nature", nature).count();
    }

    /** Inscription au bac à sable : le courriel confirmé suffit, l'organisation est acceptée sans validation humaine. */
    private UUID inscrire(String nom) throws Exception {
        String courriel = "cachet-" + UUID.randomUUID() + "@exemple.ca";
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/signup").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("organisation", nom, "courriel", courriel, "langue", "fr"))));
        String corps = base().queryForObject("SELECT corps FROM courriel_sortant WHERE destinataire = ? ORDER BY cree_le DESC LIMIT 1", String.class, courriel);
        Matcher m = JETON.matcher(corps);
        assertTrue(m.find());
        JsonNode confirmee = json.readTree(mvc.perform(MockMvcRequestBuilders.post("/api/v1/signup/confirmation").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("jeton", m.group(1))))).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        return UUID.fromString(confirmee.get("id").asString());
    }

    private X509Certificate installe(String etiquette) throws Exception {
        Provider p = Security.getProvider("SunPKCS11").configure(module.toString());
        KeyStore jeton = KeyStore.getInstance("PKCS11", p);
        jeton.load(null, JetonSoftHsm.PIN.toCharArray());
        return (X509Certificate) jeton.getCertificate(etiquette);
    }

    @Test
    void l_organisation_verifiee_recoit_son_cachet_approuve_installe_puis_renouvele() throws Exception {
        UUID org = inscrire("Clinique, Sud");
        String sujet = SujetCachet.de("Clinique, Sud", new IdentifiantOrganisation(org));
        Map<String, Object> demande = ligne(org);
        assertEquals("a-deposer", demande.get("etat"));
        assertEquals(sujet, demande.get("sujet"));
        assertEquals(DemanderCachetOrganisation.DEMANDEUR_AUTOMATIQUE, demande.get("demandeur"));
        UUID cachet = (UUID) demande.get("id");

        suivi.executer();
        List<UUID> deposees = autorite.pour(sujet);
        assertEquals(1, deposees.size());
        JsonNode depot = autorite.demandes.get(deposees.getFirst()).depot();
        assertEquals("signatures", depot.get("autorite").asString());
        assertEquals("cachet-organisation", depot.get("profil").asString());
        assertEquals(DemanderCachetOrganisation.DEMANDEUR_AUTOMATIQUE, depot.get("demandeur").asString());
        assertTrue(AutoriteEnregistrementDEssai.signee(depot), "preuve de possession : la demande est signée par la clé du module");
        assertEquals("depose", etat(cachet));
        assertEquals(deposees.getFirst(), ligne(org).get("demande"));

        suivi.executer();
        assertEquals("depose", etat(cachet), "en attente de l'opérateur");

        X509Certificate premier = autorite.approuver(deposees.getFirst(), Duration.ofDays(10));
        suivi.executer();
        assertEquals("emis", etat(cachet));
        assertEquals(premier, installe("cachet-" + cachet), "le certificat délivré remplace le certificat provisoire auprès de la clé");
        Map<String, Object> renouvellement = ligne(org);
        assertEquals("a-deposer", renouvellement.get("etat"), "à moins du préavis de 30 jours : renouvellement demandé");
        assertEquals(SuivreCachetsOrganisation.DEMANDEUR_RENOUVELLEMENT, renouvellement.get("demandeur"));

        suivi.executer();
        List<UUID> deposees2 = autorite.pour(sujet);
        assertEquals(2, deposees2.size(), "un seul renouvellement");
        UUID depot2 = deposees2.stream().filter(d -> !d.equals(deposees.getFirst())).findFirst().orElseThrow();
        autorite.approuver(depot2, Duration.ofDays(400));
        suivi.executer();
        assertEquals("emis", etat((UUID) renouvellement.get("id")));
        assertEquals("remplace", etat(cachet));
        assertEquals(2, base().queryForObject("SELECT count(*) FROM cachet_organisation WHERE organisation = ?", Integer.class, org));
    }

    @Test
    void un_refus_est_enregistre_et_signale_et_le_validateur_transmis_par_une_reference_opaque() throws Exception {
        UUID org = UUID.randomUUID();
        demander.recevoir(new EvenementMetier("organisation-inscrite", new IdentifiantOrganisation(org),
                Map.of("organisation", "Refusée", "courriel", "x@exemple.ca", "validateur", "Admin@Exemple.ca")));
        UUID cachet = (UUID) ligne(org).get("id");
        suivi.executer();
        String sujet = SujetCachet.de("Refusée", new IdentifiantOrganisation(org));
        UUID depot = autorite.pour(sujet).getFirst();
        String operateur = autorite.demandes.get(depot).depot().get("demandeur").asString();
        assertTrue(operateur.matches("acteur-[0-9a-f]{40}"), operateur);
        assertFalse(operateur.contains("exemple"), "aucun courriel transmis");
        double avant = alertes("refus");
        autorite.refuser(depot, "identite-non-verifiee");
        suivi.executer();
        assertEquals("refuse", etat(cachet));
        assertEquals("identite-non-verifiee", ligne(org).get("motif"));
        assertEquals(avant + 1, alertes("refus"));
    }

    @Test
    void une_echeance_proche_et_une_reponse_inconnue_sont_signalees() throws Exception {
        UUID org = UUID.randomUUID();
        demander.recevoir(new EvenementMetier("organisation-inscrite", new IdentifiantOrganisation(org), Map.of("organisation", "Échéance")));
        UUID cachet = (UUID) ligne(org).get("id");
        String sujet = SujetCachet.de("Échéance", new IdentifiantOrganisation(org));
        suivi.executer();
        double echeances = alertes("echeance");
        autorite.approuver(autorite.pour(sujet).getFirst(), Duration.ofDays(3));
        suivi.executer();
        assertEquals("emis", etat(cachet));
        assertTrue(alertes("echeance") >= echeances + 1, "émis à trois jours de l'échéance, sans successeur émis");

        suivi.executer();
        UUID renouvellement = autorite.pour(sujet).stream().filter(d -> autorite.demandes.get(d).vue().get("etat").equals("en-attente")).findFirst().orElseThrow();
        autorite.forcerEtat(renouvellement, "suspendue");
        double echecs = alertes("echec");
        suivi.executer();
        assertTrue(alertes("echec") >= echecs + 1);
        assertEquals("depose", ligne(org).get("etat"), "rien n'est enregistré d'une réponse inconnue ; repris au passage suivant");
    }

    @Test
    void la_trace_des_reglages_ne_porte_pas_le_pin() {
        assertEquals("CachetsProprietes[url=" + autorite.url() + ", autorite=signatures, profil=cachet-organisation]", proprietes.toString());
        assertFalse(proprietes.toString().contains(JetonSoftHsm.PIN));
    }

    @Test
    void le_connecteur_interne_refuse_un_client_sans_certificat() throws Exception {
        KeyStore ancres = KeyStore.getInstance("PKCS12");
        try (FileInputStream f = new FileInputStream(autorite.magasinConfiance.toFile())) {
            ancres.load(f, AutoriteEnregistrementDEssai.MOT_DE_PASSE.toCharArray());
        }
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ancres);
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(null, tmf.getTrustManagers(), null);
        HttpClient anonyme = HttpClient.newBuilder().sslContext(tls).build();
        HttpRequest requete = HttpRequest.newBuilder(URI.create(autorite.url() + "/interne/v1/enregistrement/demandes/" + UUID.randomUUID())).build();
        assertThrows(java.io.IOException.class, () -> anonyme.send(requete, HttpResponse.BodyHandlers.ofString()));
    }

    @Test
    void une_seule_demande_en_cours_par_organisation_et_chaque_etape_une_seule_fois() {
        IdentifiantOrganisation org = new IdentifiantOrganisation(UUID.randomUUID());
        CachetOrganisation c = CachetOrganisation.demander(UUID.randomUUID(), new CachetOrganisation.Origine(org, "CN=Unique", "admin-1",
                // PostgreSQL garde la microseconde ; l'horloge Linux de la CI donne la nanoseconde.
                java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS)));
        cachets.ajouter(c);
        assertThrows(CachetDevance.class, () -> cachets.ajouter(CachetOrganisation.demander(UUID.randomUUID(), c.origine())));
        CachetOrganisation depose = c.deposer(UUID.randomUUID());
        cachets.avancer(c, depose);
        assertThrows(CachetDevance.class, () -> cachets.avancer(c, c.deposer(UUID.randomUUID())), "déjà déposé par un autre passage");
        assertEquals(List.of(depose), cachets.parEtat(EtatCachet.DEPOSE).stream().filter(x -> x.id().equals(c.id())).toList());
        assertTrue(cachets.emisDe(org).isEmpty());
    }

    @Test
    void la_base_refuse_un_etat_incoherent() {
        UUID org = UUID.randomUUID();
        String insertion = "INSERT INTO cachet_organisation (id, organisation, sujet, demandeur, cree_le, etat, demande, motif) VALUES (?, ?, 'CN=x', 'd', now(), ?, ?, ?)";
        assertThrows(Exception.class, () -> base().update(insertion, UUID.randomUUID(), org, "emis", UUID.randomUUID(), null), "émis sans certificat");
        assertThrows(Exception.class, () -> base().update(insertion, UUID.randomUUID(), org, "depose", null, null), "déposé sans numéro de dépôt");
        assertThrows(Exception.class, () -> base().update(insertion, UUID.randomUUID(), org, "refuse", UUID.randomUUID(), null), "refus sans motif");
        assertThrows(Exception.class, () -> base().update(insertion, UUID.randomUUID(), org, "suspendu", UUID.randomUUID(), null), "état inconnu");
    }
}
