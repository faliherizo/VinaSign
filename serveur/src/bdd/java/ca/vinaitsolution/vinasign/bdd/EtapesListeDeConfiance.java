package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.enveloppe.infrastructure.Pdfs;
import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import ca.vinaitsolution.vinasign.signature.infrastructure.cle.ClePkcs12;
import ca.vinaitsolution.vinasign.signature.infrastructure.pades.CachetPades;
import tools.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

/** VS-190 : liste de confiance tenue par la plateforme, appliquée par la vérification publique. */
public class EtapesListeDeConfiance {

    private static final String LISTE = "/api/v1/platform/trust-list";
    private static final String SUJET_PLATEFORME = "exploitation-bdd";
    private static final JwtRequestPostProcessor PLATEFORME = jwt().jwt(j -> j.subject(SUJET_PLATEFORME))
            .authorities(new SimpleGrantedAuthority("ROLE_administrateur-plateforme"));

    @Autowired
    Api api;

    private X509Certificate ac;
    private String empreinte;
    private byte[] scelle;

    @Etantdonné("un PDF scellé par un cachet émis par une AC qui n'est pas dans la liste de confiance")
    public void pdfHorsListe() throws Exception {
        // Clé d'AC neuve à chaque scénario : la liste, partagée par la base d'essai, ne la contient pas encore.
        KeyPair cleAc = Certificats.paire("RSA");
        ac = Certificats.autorite(cleAc);
        empreinte = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(ac.getEncoded()));
        scelle = new CachetPades(new ClePkcs12(Certificats.magasin(Files.createTempDirectory("bdd-lc"), "RSA", "s".toCharArray(), cleAc),
                "s".toCharArray()), null, Clock.systemUTC()).scellerPdf(Pdfs.pages(1), "VS-190");
    }

    private List<String> motifs(String operation) throws Exception {
        List<String> codes = new ArrayList<>();
        api.executer(get("/api/v1/referentiels/motif-liste-confiance"));
        api.corps().get("valeurs").forEach(v -> {
            if (operation.equals(v.path("attributs").path("operation").asString())) {
                codes.add(v.get("code").asString());
            }
        });
        return codes;
    }

    private void ajouter(JwtRequestPostProcessor qui, String motif) throws Exception {
        String pem = "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(ac.getEncoded()) + "\n-----END CERTIFICATE-----\n";
        api.executer(post(LISTE + "/anchors").with(qui).contentType(MediaType.APPLICATION_JSON)
                .content(api.json().writeValueAsString(Map.of("certificat", pem, "motif", motif))));
    }

    @Etantdonné("cette AC est dans la liste de confiance")
    public void dansLaListe() throws Exception {
        ajouter(PLATEFORME, motifs("ajout").get(0));
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(201);
    }

    @Quand("l'administrateur de la plateforme ajoute cette AC à la liste pour un motif d'ajout")
    public void ajouterPourAjout() throws Exception {
        ajouter(PLATEFORME, motifs("ajout").get(0));
    }

    @Quand("l'administrateur de la plateforme ajoute cette AC à la liste pour un motif de retrait")
    public void ajouterPourRetrait() throws Exception {
        ajouter(PLATEFORME, motifs("retrait").get(0));
    }

    @Quand("un administrateur d'organisation ajoute cette AC à la liste")
    public void ajouterParOrganisation() throws Exception {
        ajouter(jwt().authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation")), motifs("ajout").get(0));
    }

    @Quand("l'administrateur de la plateforme retire cette AC de la liste pour un motif de retrait")
    public void retirer() throws Exception {
        api.executer(post(LISTE + "/anchors/" + empreinte + "/removal").with(PLATEFORME).contentType(MediaType.APPLICATION_JSON)
                .content(api.json().writeValueAsString(Map.of("motif", motifs("retrait").get(0)))));
    }

    @Alors("l'historique de la liste montre l'ajout puis le retrait de cette AC, par l'administrateur de la plateforme")
    public void historique() throws Exception {
        api.executer(get(LISTE).with(PLATEFORME));
        List<JsonNode> miens = new ArrayList<>();
        api.corps().get("historique").forEach(m -> {
            if (empreinte.equals(m.get("empreinte").asString())) {
                miens.add(m);
            }
        });
        assertThat(miens).extracting(m -> m.get("operation").asString()).containsExactly("ajout", "retrait");
        assertThat(miens).allSatisfy(m -> assertThat(m.get("acteur").asString()).isEqualTo(SUJET_PLATEFORME));
        assertThat(miens.get(1).get("version").asLong()).isGreaterThan(miens.get(0).get("version").asLong());
        assertThat(api.corps().get("ancres").findValuesAsString("empreinte")).doesNotContain(empreinte);
    }

    @Quand("un tiers sans compte vérifie ce PDF scellé")
    public void verifier() throws Exception {
        api.executer(post("/api/v1/verifications").contentType("application/pdf").content(scelle));
    }

    @Alors("le rapport dit le document intègre mais hors de la liste de confiance")
    public void horsDeLaListe() throws Exception {
        assertThat(api.corps().get("integre").asBoolean()).isTrue();
        assertThat(api.corps().get("surListeDeConfiance").asBoolean()).isFalse();
    }

    @Alors("le rapport dit le document intègre et sur la liste de confiance")
    public void surLaListe() throws Exception {
        assertThat(api.corps().get("integre").asBoolean()).isTrue();
        assertThat(api.corps().get("surListeDeConfiance").asBoolean()).as(api.corps().toString()).isTrue();
    }
}
