package ca.vinaitsolution.vinasign.confiance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import ca.vinaitsolution.vinasign.commun.domain.Acteur;
import ca.vinaitsolution.vinasign.confiance.application.port.HistoriqueListe;
import ca.vinaitsolution.vinasign.confiance.domain.ListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationListe;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationRefusee.ListeModifieeEntreTemps;
import ca.vinaitsolution.vinasign.confiance.domain.OperationListe;
import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import ca.vinaitsolution.vinasign.signature.infrastructure.cle.ClePkcs12;
import ca.vinaitsolution.vinasign.signature.infrastructure.pades.CachetPades;
import ca.vinaitsolution.vinasign.signature.infrastructure.verification.VerificateurPadesTest;
import ca.vinaitsolution.vinasign.support.PostgresDeTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseDataSource;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * VS-190 — liste de confiance VinaSign tenue par l'administration de la plateforme : versions, motifs du référentiel,
 * historique en ajout seulement ; la vérification publique ne reconnaît que ce qui remonte à la liste. La base est
 * partagée : chaque essai part de la version courante et ajoute ses propres ancres (certificat neuf à chaque appel).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresDeTest.class)
class ListeDeConfianceApiTest {

    private static final String LISTE = "/api/v1/platform/trust-list";
    private static final JwtRequestPostProcessor PLATEFORME = jwt().jwt(j -> j.subject("exploitation"))
            .authorities(new SimpleGrantedAuthority("ROLE_administrateur-plateforme"));
    private static final JwtRequestPostProcessor ORGANISATION = jwt().jwt(j -> j.subject("admin-org"))
            .authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"));

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired HistoriqueListe historique;
    @Autowired @LiquibaseDataSource DataSource proprietaire;

    private JsonNode corps(MockHttpServletResponse r) throws Exception {
        return json.readTree(r.getContentAsString(StandardCharsets.UTF_8));
    }

    /** Motifs du référentiel applicables à l'opération, découverts par l'API. */
    private List<String> motifs(String operation) throws Exception {
        List<String> codes = new ArrayList<>();
        corps(mvc.perform(MockMvcRequestBuilders.get("/api/v1/referentiels/motif-liste-confiance")).andReturn().getResponse())
                .get("valeurs").forEach(v -> {
                    if (operation.equals(v.path("attributs").path("operation").asString())) {
                        codes.add(v.get("code").asString());
                    }
                });
        return codes;
    }

    private static String pem(X509Certificate certificat) throws Exception {
        return "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(certificat.getEncoded()) + "\n-----END CERTIFICATE-----\n";
    }

    private static String empreinte(X509Certificate certificat) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(certificat.getEncoded()));
    }

    private MockHttpServletResponse ajouter(String certificat, String motif) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(LISTE + "/anchors").with(PLATEFORME).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("certificat", certificat, "motif", motif)))).andReturn().getResponse();
    }

    private MockHttpServletResponse retirer(String empreinte, String motif) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(LISTE + "/anchors/" + empreinte + "/removal").with(PLATEFORME)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("motif", motif)))).andReturn().getResponse();
    }

    private JsonNode liste() throws Exception {
        return corps(mvc.perform(MockMvcRequestBuilders.get(LISTE).with(PLATEFORME)).andReturn().getResponse());
    }

    private JsonNode verifier(byte[] pdf) throws Exception {
        return corps(mvc.perform(MockMvcRequestBuilders.post("/api/v1/verifications").contentType("application/pdf").content(pdf))
                .andReturn().getResponse());
    }

    /** VS-158 : la racine d'une autorité commerciale s'ajoute sous son propre motif, consigné tel quel à l'historique. */
    @Test
    void une_autorite_externe_a_son_propre_motif_d_ajout() throws Exception {
        X509Certificate ac = Certificats.autorite(Certificats.paire("RSA"));
        assertThat(motifs("ajout")).contains("autorite-externe");
        MockHttpServletResponse ajout = ajouter(pem(ac), "autorite-externe");
        assertThat(ajout.getStatus()).as(ajout.getContentAsString()).isEqualTo(201);
        assertThat(corps(ajout).get("motif").asString()).isEqualTo("autorite-externe");
        assertThat(retirer(empreinte(ac), motifs("retrait").get(0)).getStatus()).isEqualTo(200);
    }

    @Test
    void un_ajout_puis_un_retrait_produisent_deux_versions_tracees_et_changent_la_reconnaissance() throws Exception {
        // Clé d'AC propre à l'essai : aucune autre ancre de la liste partagée ne la reconnaît.
        KeyPair cleAc = Certificats.paire("RSA");
        X509Certificate ac = Certificats.autorite(cleAc);
        byte[] scelle = new CachetPades(new ClePkcs12(Certificats.magasin(Files.createTempDirectory("lc"), "RSA", "s".toCharArray(), cleAc),
                "s".toCharArray()), null, Clock.systemUTC()).scellerPdf(VerificateurPadesTest.pdf(), "VS-190");
        long avant = liste().get("version").asLong();

        MockHttpServletResponse ajout = ajouter(pem(ac), motifs("ajout").get(0));
        assertThat(ajout.getStatus()).as(ajout.getContentAsString()).isEqualTo(201);
        assertThat(corps(ajout).get("version").asLong()).isEqualTo(avant + 1);
        assertThat(corps(ajout).get("acteur").asString()).isEqualTo("exploitation");
        JsonNode apresAjout = liste();
        assertThat(apresAjout.get("ancres").findValuesAsString("empreinte")).contains(empreinte(ac));
        assertThat(verifier(scelle).get("surListeDeConfiance").asBoolean()).as("remonte à l'ancre ajoutée").isTrue();

        MockHttpServletResponse retrait = retirer(empreinte(ac), motifs("retrait").get(0));
        assertThat(retrait.getStatus()).as(retrait.getContentAsString()).isEqualTo(200);
        JsonNode apresRetrait = liste();
        assertThat(apresRetrait.get("version").asLong()).isEqualTo(avant + 2);
        assertThat(apresRetrait.get("ancres").findValuesAsString("empreinte")).doesNotContain(empreinte(ac));
        assertThat(apresRetrait.get("historique").findValuesAsString("operation")).contains("ajout", "retrait");
        JsonNode verification = verifier(scelle);
        assertThat(verification.get("integre").asBoolean()).isTrue();
        assertThat(verification.get("surListeDeConfiance").asBoolean()).as("ancre retirée : plus rattaché").isFalse();
        assertThat(verification.get("signatures").get(0).get("ancreDeConfiance").asBoolean()).isFalse();
    }

    @Test
    void les_refus_disent_quoi_corriger() throws Exception {
        X509Certificate ac = Certificats.autorite(Certificats.paire("RSA"));
        String ajout = motifs("ajout").get(0);
        assertThat(ajouter(pem(ac), ajout).getStatus()).isEqualTo(201);
        assertThat(ajouter(pem(ac), ajout).getStatus()).as("déjà présente").isEqualTo(409);
        assertThat(corps(ajouter(pem(Certificats.pour(Certificats.paire("RSA").getPublic())), ajout)).get("type").asString())
                .as("certificat de cachet, pas d'AC").endsWith("certificat-non-ancre");
        assertThat(ajouter("pas un certificat", ajout).getStatus()).isEqualTo(422);
        assertThat(ajouter(pem(Certificats.autorite(Certificats.paire("RSA"))), motifs("retrait").get(0)).getStatus()).as("motif de retrait").isEqualTo(422);
        assertThat(ajouter(pem(Certificats.autorite(Certificats.paire("RSA"))), "invente").getStatus()).isEqualTo(422);
        assertThat(retirer("0".repeat(64), motifs("retrait").get(0)).getStatus()).as("absente").isEqualTo(404);
        assertThat(retirer("ZZ", motifs("retrait").get(0)).getStatus()).as("empreinte mal formée").isEqualTo(400);
    }

    @Test
    void seule_l_administration_de_la_plateforme_tient_la_liste() throws Exception {
        assertThat(mvc.perform(MockMvcRequestBuilders.get(LISTE).with(ORGANISATION)).andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(mvc.perform(MockMvcRequestBuilders.get(LISTE)).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mvc.perform(MockMvcRequestBuilders.post(LISTE + "/anchors").with(ORGANISATION).contentType(MediaType.APPLICATION_JSON)
                .content("{\"certificat\":\"x\",\"motif\":\"nouvelle-ac\"}")).andReturn().getResponse().getStatus()).isEqualTo(403);
    }

    @Test
    void l_historique_est_en_ajout_seulement_et_une_version_deja_ecrite_est_refusee() throws Exception {
        assertThat(ajouter(pem(Certificats.autorite(Certificats.paire("RSA"))), motifs("ajout").get(0)).getStatus()).isEqualTo(201);
        ListeDeConfiance courante = ListeDeConfiance.rejouer(historique.toutes());
        ModificationListe derniere = historique.toutes().get((int) courante.version() - 1);
        ModificationListe concurrente = new ModificationListe(derniere.version(), OperationListe.RETRAIT, derniere.ancre(),
                "fin-de-vie", new Acteur("autre-admin"), Instant.now());
        assertThatThrownBy(() -> historique.consigner(concurrente)).isInstanceOf(ListeModifieeEntreTemps.class);
        JdbcTemplate base = new JdbcTemplate(proprietaire);
        assertThatThrownBy(() -> base.update("UPDATE liste_confiance_modification SET motif = 'x'")).hasMessageContaining("ajout seulement");
        assertThatThrownBy(() -> base.update("DELETE FROM ancre_confiance")).hasMessageContaining("ajout seulement");
    }
}
