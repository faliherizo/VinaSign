package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.bouncycastle.asn1.x509.Extension;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;

/** VS-175 : ce que portent les certificats émis (AIA, CDP) est exactement ce que sert le connecteur public. */
class PublicationIntegreTest extends ServiceEssai {

    @Autowired
    ConnecteurPublic connecteurPublic;
    @Autowired
    EmettreCertificat emettre;
    @Autowired
    ObjectMapper json;

    private HttpResponse<byte[]> public_(String chemin) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + connecteurPublic.port() + chemin)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static X509Certificate premier(String fichier) {
        return ChainePem.lire(CERTIFICATS.fichier(fichier)).get(0);
    }

    @Test
    void les_certificats_des_ac_en_ligne_et_de_la_racine_sont_servis_en_der() throws Exception {
        HttpResponse<byte[]> signatures = public_("/ac/signatures.cer");
        assertThat(signatures.statusCode()).isEqualTo(200);
        assertThat(signatures.headers().firstValue("Content-Type")).hasValue("application/pkix-cert");
        assertThat(signatures.body()).isEqualTo(premier("ac-signatures.pem").getEncoded());
        assertThat(public_("/ac/racine.cer").body()).isEqualTo(premier("ac.pem").getEncoded());
        assertThat(public_("/ac/inconnue.cer").statusCode()).isEqualTo(404);
    }

    @Test
    void les_empreintes_publiees_sont_le_sha256_des_certificats() throws Exception {
        HttpResponse<byte[]> reponse = public_("/ac/empreintes");
        assertThat(reponse.statusCode()).isEqualTo(200);
        List<Map<String, String>> acs = json.readValue(reponse.body(), new TypeReference<>() { });
        String attendue = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(premier("ac.pem").getEncoded()));
        assertThat(acs).extracting(ac -> ac.get("code")).containsExactly("racine", "signatures");
        assertThat(json.readTree(reponse.body()).get(0).get("taille").asInt()).isEqualTo(premier("ac.pem").getEncoded().length);
        assertThat(acs.get(0)).containsEntry("empreinteSha256", attendue)
                .containsEntry("sujet", premier("ac.pem").getSubjectX500Principal().getName())
                .containsEntry("fin", premier("ac.pem").getNotAfter().toInstant().toString());
    }

    @Test
    void la_politique_publiee_est_servie_en_pdf() throws Exception {
        HttpResponse<byte[]> pc = public_("/politiques/pc.pdf");
        assertThat(pc.statusCode()).isEqualTo(200);
        assertThat(pc.headers().firstValue("Content-Type")).hasValue("application/pdf");
        assertThat(new String(pc.body(), StandardCharsets.US_ASCII)).isEqualTo(POLITIQUE_PDF);
        assertThat(public_("/politiques/dpc.pdf").statusCode()).isEqualTo(404);
    }

    @Test
    void l_inventaire_des_politiques_annonce_version_date_empreinte_et_taille_sans_chemin() throws Exception {
        HttpResponse<byte[]> reponse = public_("/politiques");
        assertThat(reponse.statusCode()).isEqualTo(200);
        List<Map<String, Object>> politiques = json.readValue(reponse.body(), new TypeReference<>() { });
        byte[] pdf = POLITIQUE_PDF.getBytes(StandardCharsets.US_ASCII);
        assertThat(politiques).singleElement().satisfies(p -> assertThat(p).containsOnly(Map.entry("code", "pc"),
                Map.entry("version", POLITIQUE_VERSION), Map.entry("date", "2027-05-28"),
                Map.entry("empreinteSha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(pdf))),
                Map.entry("taille", pdf.length)));
    }

    @Test
    void un_certificat_emis_porte_les_adresses_que_sert_le_service() throws Exception {
        var cle = KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic();
        X509Certificate tsa = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(
                emettre.emettre(new EmettreCertificat.Demande("signatures", "tsa", "CN=TSA publication ESSAI", cle))));
        String aia = new String(tsa.getExtensionValue(Extension.authorityInfoAccess.getId()), StandardCharsets.ISO_8859_1);
        String cdp = new String(tsa.getExtensionValue(Extension.cRLDistributionPoints.getId()), StandardCharsets.ISO_8859_1);
        assertThat(aia).contains("http://pki.exemple.ca/ac/signatures.cer");
        assertThat(cdp).contains("http://pki.exemple.ca/crl/signatures.crl");
    }
}
