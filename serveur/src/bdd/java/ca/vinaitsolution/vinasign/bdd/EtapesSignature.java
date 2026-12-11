package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.enveloppe.infrastructure.Pdfs;
import ca.vinaitsolution.vinasign.signature.application.port.Cachet;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest.Application;
import tools.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseDataSource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Signature d'empreinte (SignerEmpreinte) par une application, et vérification publique sans compte (VerifierDocument)
 * d'un PDF scellé ou d'une empreinte et de sa signature CMS. Le cachet est celui de la plateforme (magasin d'essai).
 */
public class EtapesSignature {

    @Autowired
    Api api;

    /** Accès direct : Api est un mandataire de portée scénario, ses champs ne se lisent pas à travers lui. */
    @Autowired
    tools.jackson.databind.ObjectMapper json;

    @Autowired
    ApplicationsDeTest applications;

    @Autowired
    Cachet cachet;

    @Autowired
    @LiquibaseDataSource
    DataSource proprietaire;

    private final Map<String, Application> applicationsSignataires = new java.util.HashMap<>();
    private byte[] document;
    private String empreinte;
    private String cms;
    private byte[] pdf;

    /** Organisation d'une application signataire du scénario (VS-157 : son administrateur choisit le fournisseur). */
    public UUID organisation(String nom) {
        return applicationsSignataires.get(nom).organisation();
    }

    /** PDF du scénario, scellé ou non, pour la vérification et son rapport (VS-191). */
    public byte[] pdf() {
        return pdf;
    }

    private static String sha256(byte[] contenu) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenu));
    }

    private JsonNode corps() throws Exception {
        return api.corps();
    }

    // ---------------------------------------------------------------- signature d'empreinte (SignerEmpreinte)

    @Etantdonné("{string}, une application qui fait signer des empreintes")
    public void application(String nom) {
        applicationsSignataires.put(nom, applications.enregistrer("empreintes-signer"));
    }

    @Etantdonné("l'application conserve chez elle un document dont elle calcule l'empreinte SHA-256")
    public void documentLocal() throws Exception {
        document = ("Note clinique " + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8);
        empreinte = sha256(document);
    }

    private void signer(String nom, String portee, String sha) throws Exception {
        Application a = applicationsSignataires.get(nom);
        api.executer(post("/api/v1/empreintes/signature")
                .with(jwt().jwt(j -> j.subject(a.clientId()).claim("org", a.organisation().toString()).claim("client_id", a.clientId()))
                        .authorities(new SimpleGrantedAuthority("SCOPE_" + portee)))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("sha256", sha))));
        if (api.reponse().getStatus() == 200) {
            cms = corps().get("cms").asString();
        }
    }

    @Quand("{string} fait signer l'empreinte de son document")
    public void signerEmpreinte(String nom) throws Exception {
        signer(nom, "empreintes-signer", empreinte);
    }

    @Etantdonné("{string} a fait signer l'empreinte de son document")
    public void empreinteSignee(String nom) throws Exception {
        signerEmpreinte(nom);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
    }

    @Quand("{string} fait signer l'empreinte de son document avec un jeton sans la portée de signature d'empreinte")
    public void sansPortee(String nom) throws Exception {
        signer(nom, "enveloppes-lire", empreinte);
    }

    @Quand("{string} fait signer l'empreinte mal formée {string}")
    public void malFormee(String nom, String sha) throws Exception {
        signer(nom, "empreintes-signer", sha);
    }

    @Alors("la signature CMS rendue se vérifie avec le document, que VinaSign n'a jamais reçu")
    public void cmsVerifiable() throws Exception {
        CMSSignedData signee = new CMSSignedData(new CMSProcessableByteArray(document), Base64.getDecoder().decode(cms));
        SignerInformation s = signee.getSignerInfos().getSigners().iterator().next();
        @SuppressWarnings("unchecked")
        X509CertificateHolder c = (X509CertificateHolder) signee.getCertificates().getMatches(s.getSID()).iterator().next();
        assertThat(s.verify(new JcaSimpleSignerInfoVerifierBuilder().build(c))).isTrue();
    }

    @Alors("la signature est déclarée non horodatée, faute d'autorité d'horodatage configurée")
    public void nonHorodatee() throws Exception {
        assertThat(corps().get("horodatee").asBoolean()).isFalse();
    }

    @Alors("la signature de l'empreinte est consignée au journal d'audit de l'organisation de {string}")
    public void audit(String nom) {
        Application a = applicationsSignataires.get(nom);
        assertThat(new JdbcTemplate(proprietaire).queryForObject(
                "SELECT count(*) FROM journal_audit WHERE tenant_id = ? AND action = 'empreinte-signee' AND cible = ?", Integer.class,
                a.organisation(), empreinte)).isEqualTo(1);
    }

    // ---------------------------------------------------------------- vérification publique (VerifierDocument)

    @Etantdonné("un PDF scellé par le cachet de la plateforme")
    public void pdfScelle() {
        pdf = cachet.scellerPdf(Pdfs.pages(1), "Scénario de vérification");
    }

    @Etantdonné("un PDF jamais signé")
    public void pdfNonSigne() {
        pdf = Pdfs.pages(1);
    }

    @Etantdonné("un octet couvert par le sceau du PDF est modifié")
    public void alterer() {
        // Un chiffre de la /MediaBox, dans la plage d'octets couverte par la signature.
        String texte = new String(pdf, StandardCharsets.ISO_8859_1);
        int i = texte.indexOf("/MediaBox");
        assertThat(i).isPositive();
        while (!Character.isDigit(texte.charAt(i)) || texte.charAt(i) == '0') {
            i++;
        }
        pdf = pdf.clone();
        pdf[i] = (byte) (pdf[i] == '9' ? '8' : pdf[i] + 1);
    }

    @Quand("un tiers sans compte vérifie ce PDF")
    public void verifierPdf() throws Exception {
        api.executer(post("/api/v1/verifications").contentType("application/pdf").content(pdf));
    }

    @Quand("un tiers sans compte soumet à la vérification un fichier qui n'est pas un PDF")
    public void verifierNonPdf() throws Exception {
        api.executer(post("/api/v1/verifications").contentType("application/pdf").content(new byte[] {1, 2}));
    }

    private void verifierEmpreinte(String sha, String signature) throws Exception {
        api.executer(post("/api/v1/verifications").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("sha256", sha, "cms", signature))));
    }

    @Quand("un tiers sans compte vérifie l'empreinte du document et sa signature")
    public void verifierEmpreinteSignee() throws Exception {
        verifierEmpreinte(empreinte, cms);
    }

    @Quand("un tiers sans compte vérifie cette signature contre l'empreinte d'un autre document")
    public void verifierAutreEmpreinte() throws Exception {
        verifierEmpreinte(sha256("Un autre document".getBytes(StandardCharsets.UTF_8)), cms);
    }

    @Quand("un tiers sans compte vérifie l'empreinte {string} avec la signature {string}")
    public void verifierMalFormee(String sha, String signature) throws Exception {
        verifierEmpreinte(sha, signature);
    }

    @Alors("le rapport de vérification dit le document intègre, au niveau {string}")
    public void integre(String niveau) throws Exception {
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
        assertThat(corps().get("integre").asBoolean()).isTrue();
        assertThat(corps().get("niveau").asString()).isEqualTo(niveau);
    }

    @Alors("le rapport de vérification dit le document non intègre")
    public void nonIntegre() throws Exception {
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
        assertThat(corps().get("integre").asBoolean()).isFalse();
    }
}
