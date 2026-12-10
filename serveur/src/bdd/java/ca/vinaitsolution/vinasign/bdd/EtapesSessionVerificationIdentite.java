package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.commun.application.port.ExecutionOrganisation;
import ca.vinaitsolution.vinasign.commun.application.port.LecturePreuvesSignataires;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Vérification d'identité du signataire chez un fournisseur générique : l'adresse de redirection et le secret partagé du
 * rappel sont ceux du fournisseur d'essai déclaré ici ; le test répond comme lui, par un rappel signé.
 */
public class EtapesSessionVerificationIdentite {

    /** Secret propre à l'exécution : aucun secret dans le dépôt. */
    static final String SECRET = UUID.randomUUID() + "-" + UUID.randomUUID();
    static final String ADRESSE = "https://idv.exemple.test/verifier";

    /** Fournisseur d'identité générique configuré pour les scénarios. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Fournisseur {

        @Bean
        DynamicPropertyRegistrar bddFournisseurVerificationIdentite() {
            return r -> {
                r.add("vinasign.session.verification-identite.fournisseur", () -> "generique");
                r.add("vinasign.session.verification-identite.url", () -> ADRESSE + "?ref={reference}&lang={langue}");
                r.add("vinasign.session.verification-identite.secret", () -> SECRET);
            };
        }
    }

    @Autowired
    Api api;

    @Autowired
    tools.jackson.databind.ObjectMapper json;

    @Autowired
    org.springframework.test.web.servlet.MockMvc mvc;

    @Autowired
    EtapesSession session;

    @Autowired
    LecturePreuvesSignataires preuves;

    @Autowired
    ExecutionOrganisation execution;

    private String verification;
    private String reference;
    private String adresse;

    @Etantdonné("une enveloppe envoyée par l'application d'envoi à {string} au niveau exigeant une vérification d'identité")
    public void envoyee(String nom) throws Exception {
        String niveau = session.codeOu("niveau-authentification", v -> "verification-identite".equals(v.path("attributs").path("methode").asString()));
        Map<String, Object> s = session.signataire(nom, 1);
        s.put("niveau", niveau);
        session.envoyer(List.of(s));
    }

    @Quand("{string} démarre la vérification de son identité")
    public void demarre(String nom) throws Exception {
        MockHttpServletResponse r = session.depuisSession(nom, post("/api/v1/signataire/verification-identite"), null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        verification = api.corps().get("verification").asString();
        adresse = api.corps().get("url").asString();
        assertThat(adresse).startsWith(ADRESSE + "?");
        reference = URLDecoder.decode(URI.create(adresse).getRawQuery().replaceAll(".*ref=([^&]*).*", "$1"), StandardCharsets.UTF_8);
    }

    /** Vérification menée jusqu'au rappel de réussite, pour une session ouverte par d'autres étapes (VS-130). */
    void reussiePourJeton(String jeton) throws Exception {
        MockHttpServletResponse r = api.executer(post("/api/v1/signataire/verification-identite").header("X-Session-Signataire", jeton));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        adresse = api.corps().get("url").asString();
        reference = URLDecoder.decode(URI.create(adresse).getRawQuery().replaceAll(".*ref=([^&]*).*", "$1"), StandardCharsets.UTF_8);
        reussie();
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(204);
    }

    @Alors("{string} est envoyée chez le fournisseur dans sa langue")
    public void dansSaLangue(String nom) {
        assertThat(adresse).endsWith("&lang=" + session.vue(nom).get("langue").asString());
    }

    private static String signature(byte[] corps, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "sha256=" + HexFormat.of().formatHex(mac.doFinal(corps));
    }

    private void rappel(Map<String, String> resultat, String secret) throws Exception {
        byte[] corps = json.writeValueAsBytes(resultat);
        api.executer(post("/api/v1/verification-identite/rappel").contentType(MediaType.APPLICATION_JSON)
                .header("X-VinaSign-Signature", signature(corps, secret)).content(corps));
    }

    @Quand("le fournisseur rappelle que la vérification a réussi")
    public void reussie() throws Exception {
        rappel(Map.of("reference", reference, "resultat", "reussie", "methode", "piece-identite", "assurance", "substantiel"), SECRET);
    }

    @Quand("le fournisseur rappelle que la vérification a échoué")
    public void echouee() throws Exception {
        rappel(Map.of("reference", reference, "resultat", "echouee"), SECRET);
    }

    @Quand("un rappel de réussite arrive signé d'un autre secret")
    public void autreSecret() throws Exception {
        rappel(Map.of("reference", reference, "resultat", "reussie"), "autre-" + UUID.randomUUID() + UUID.randomUUID());
    }

    @Quand("un rappel de réussite arrive pour une référence inconnue")
    public void referenceInconnue() throws Exception {
        rappel(Map.of("reference", "inconnue-" + UUID.randomUUID(), "resultat", "reussie"), SECRET);
    }

    @Alors("la vérification suivie par {string} est {string}")
    public void etat(String nom, String etat) throws Exception {
        MockHttpServletResponse r = session.depuisSession(nom, get("/api/v1/signataire/verification-identite/" + verification), null);
        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(api.corps().get("etat").asString()).isEqualTo(etat);
    }

    @Quand("{string} consulte la vérification d'une autre session")
    public void autreSession(String nom) throws Exception {
        session.depuisSession(nom, get("/api/v1/signataire/verification-identite/" + verification), null);
    }

    @Quand("on démarre une vérification d'identité sans session de signataire")
    public void sansSession() throws Exception {
        api.executer(post("/api/v1/signataire/verification-identite"));
    }

    @Alors("la preuve de {string} consigne le fournisseur, la méthode et l'assurance de la vérification")
    public void preuve(String nom) {
        List<String> methodes = execution.pour(new IdentifiantOrganisation(session.application().organisation()), "plateforme:essai",
                () -> preuves.de(UUID.fromString(session.enveloppe())).get(0).methodesAttestees());
        assertThat(methodes).containsExactly("idv", "fournisseur:generique", "methode:piece-identite", "assurance:substantiel");
    }
}
