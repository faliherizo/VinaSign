package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.ocsp.BasicOCSPResp;
import org.bouncycastle.cert.ocsp.CertificateID;
import org.bouncycastle.cert.ocsp.CertificateStatus;
import org.bouncycastle.cert.ocsp.OCSPReqBuilder;
import org.bouncycastle.cert.ocsp.OCSPResp;
import org.bouncycastle.cert.ocsp.OCSPRespBuilder;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

public class EtapesStatut {

    private static final java.util.Map<Integer, String> STATUTS = java.util.Map.of(
            OCSPRespBuilder.MALFORMED_REQUEST, "malformedRequest", OCSPRespBuilder.UNAUTHORIZED, "unauthorized",
            OCSPRespBuilder.INTERNAL_ERROR, "internalError", OCSPRespBuilder.SUCCESSFUL, "successful");

    @Autowired
    EmettreCertificat emettre;

    @Autowired
    ConnecteurPublic connecteurPublic;

    @Autowired
    JdbcTemplate jdbc;

    private Path dossier;
    private X509Certificate certificat;
    private X509Certificate ac;
    private String sortie;
    private OCSPResp reponse;

    private String url() {
        return "http://localhost:" + connecteurPublic.port() + "/ocsp";
    }

    @Etantdonné("un certificat de TSA émis par l'AC {string}")
    public void certificatEmis(String autorite) throws Exception {
        dossier = Files.createTempDirectory("ocsp-bdd");
        var cle = KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic();
        certificat = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(
                emettre.emettre(new EmettreCertificat.Demande(autorite, "tsa", "CN=VinaSign Time OCSP BDD,O=Vina IT Solution,C=CA", cle))));
        ac = ChainePem.lire(ServiceEssai.CERTIFICATS.fichier("ac-signatures.pem")).get(0);
        Files.writeString(dossier.resolve("certificat.pem"), CertificatsDEssai.pem(certificat));
        Files.writeString(dossier.resolve("ac.pem"), CertificatsDEssai.pem(ac));
        Files.writeString(dossier.resolve("racine.pem"), CertificatsDEssai.pem(ServiceEssai.CERTIFICATS.ac.certificat()));
        Files.writeString(dossier.resolve("ancres.pem"), CertificatsDEssai.pem(ac) + CertificatsDEssai.pem(ServiceEssai.CERTIFICATS.ac.certificat()));
    }

    @Etantdonné("ce certificat est révoqué au registre pour le motif {string}")
    public void revoquer(String motif) {
        // La révocation sous double contrôle arrive avec VS-174 : le scénario écrit l'état que ce cas d'usage produira.
        jdbc.update("update certificat_emis set revoque_le = now() - interval '1 minute', motif_revocation = ? "
                + "where autorite = 'signatures' and numero = ?", motif, certificat.getSerialNumber().toString(16));
    }

    private void openssl(String... arguments) throws Exception {
        List<String> commande = new ArrayList<>(List.of("openssl", "ocsp", "-url", url(), "-CAfile",
                dossier.resolve("ancres.pem").toString(), "-resp_text"));
        commande.addAll(List.of(arguments));
        Process p = new ProcessBuilder(commande).redirectErrorStream(true).start();
        sortie = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(p.waitFor(60, TimeUnit.SECONDS)).isTrue();
    }

    @Quand("openssl interroge le répondeur sur ce certificat")
    public void interrogerCertificat() throws Exception {
        openssl("-issuer", dossier.resolve("ac.pem").toString(), "-cert", dossier.resolve("certificat.pem").toString());
    }

    @Quand("openssl interroge le répondeur sur le numéro {string} de l'AC {string}")
    public void interrogerNumero(String numero, String autorite) throws Exception {
        openssl("-issuer", dossier.resolve("ac.pem").toString(), "-serial", numero);
    }

    @Quand("openssl interroge le répondeur sur ce certificat en désignant une autre AC émettrice")
    public void interrogerAutreAc() throws Exception {
        openssl("-issuer", dossier.resolve("racine.pem").toString(), "-cert", dossier.resolve("certificat.pem").toString());
    }

    @Alors("openssl vérifie la réponse et lit le statut {string}")
    public void statutOpenssl(String statut) {
        assertThat(sortie).contains("Response verify OK").containsPattern(": " + statut + "\\R");
    }

    @Alors("le nonce d'openssl est repris dans la réponse")
    public void nonce() {
        assertThat(sortie).contains("OCSP Nonce").doesNotContain("WARNING");
    }

    @Alors("le motif lu est {string}")
    public void motif(String motif) {
        assertThat(sortie).contains("Reason: " + motif);
    }

    @Alors("le répondeur refuse : {string}")
    public void refus(String motif) {
        assertThat(sortie).contains("Responder Error: " + motif);
    }

    @Quand("un client envoie au répondeur une demande illisible")
    public void illisible() throws Exception {
        HttpResponse<byte[]> http = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(url()))
                .header("Content-Type", "application/ocsp-request")
                .POST(HttpRequest.BodyPublishers.ofByteArray("pas une demande".getBytes(StandardCharsets.US_ASCII))).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(http.statusCode()).isEqualTo(200);
        reponse = new OCSPResp(http.body());
    }

    @Alors("la réponse OCSP a le statut {string}")
    public void statutReponse(String statut) {
        assertThat(STATUTS.get(reponse.getStatus())).isEqualTo(statut);
    }

    @Quand("un client interroge le répondeur par GET sur ce certificat")
    public void parGet() throws Exception {
        var id = new CertificateID(new JcaDigestCalculatorProviderBuilder().build().get(CertificateID.HASH_SHA1),
                new X509CertificateHolder(ac.getEncoded()), certificat.getSerialNumber());
        String encodee = Base64.getEncoder().encodeToString(new OCSPReqBuilder().addRequest(id).build().getEncoded());
        HttpResponse<byte[]> http = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create(url() + "/" + java.net.URLEncoder.encode(encodee, StandardCharsets.US_ASCII))).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(http.statusCode()).isEqualTo(200);
        assertThat(http.headers().firstValue("Content-Type")).hasValue("application/ocsp-response");
        reponse = new OCSPResp(http.body());
    }

    @Alors("la réponse OCSP signée donne le statut {string}")
    public void statutSigne(String statut) throws Exception {
        assertThat(reponse.getStatus()).isEqualTo(OCSPRespBuilder.SUCCESSFUL);
        BasicOCSPResp base = (BasicOCSPResp) reponse.getResponseObject();
        var delegue = ChainePem.lire(ServiceEssai.CERTIFICATS.fichier("ocsp-signatures.pem")).get(0);
        assertThat(base.isSignatureValid(new JcaContentVerifierProviderBuilder().build(delegue.getPublicKey()))).isTrue();
        assertThat(base.getResponses()[0].getCertStatus() == CertificateStatus.GOOD ? "good" : "autre").isEqualTo(statut);
        assertThat(base.getResponses()[0].getCertID().getSerialNumber()).isEqualTo(new BigInteger(1, certificat.getSerialNumber().toByteArray()));
    }
}
