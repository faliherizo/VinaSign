package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.cmp.PKIFailureInfo;
import org.bouncycastle.asn1.cmp.PKIStatus;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.oiw.OIWObjectIdentifiers;
import org.bouncycastle.tsp.TimeStampRequest;
import org.bouncycastle.tsp.TimeStampRequestGenerator;
import org.bouncycastle.tsp.TimeStampResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * VS-160 de bout en bout : VinaSign Time sur le connecteur public, jeton vérifié par OpenSSL ({@code openssl ts -verify}),
 * outil indépendant du service. OpenSSL doit être installé : son absence fait échouer l'essai.
 */
class TsaIntegreTest extends ServiceEssai {

    @Autowired
    ConnecteurPublic connecteurPublic;

    private HttpResponse<byte[]> tsa(byte[] corps, String type) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + connecteurPublic.port() + "/tsa"))
                .header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofByteArray(corps)).build(),
                HttpResponse.BodyHandlers.ofByteArray());
    }

    private static TimeStampRequest demande(ASN1ObjectIdentifier algorithme, byte[] empreinte) {
        TimeStampRequestGenerator generateur = new TimeStampRequestGenerator();
        generateur.setCertReq(true);
        return generateur.generate(algorithme, empreinte, BigInteger.valueOf(System.nanoTime()));
    }

    @Test
    void le_jeton_de_vinasign_time_est_verifie_par_openssl_avec_la_seule_ac_d_essai() throws Exception {
        byte[] document = "contrat de service".getBytes(StandardCharsets.UTF_8);
        TimeStampRequest requete = demande(NISTObjectIdentifiers.id_sha256, MessageDigest.getInstance("SHA-256").digest(document));
        HttpResponse<byte[]> reponse = tsa(requete.getEncoded(), "application/timestamp-query");
        assertThat(reponse.statusCode()).isEqualTo(200);
        assertThat(reponse.headers().firstValue("Content-Type")).hasValue("application/timestamp-reply");
        TimeStampResponse jeton = new TimeStampResponse(reponse.body());
        jeton.validate(requete);
        assertThat(jeton.getStatus()).isEqualTo(PKIStatus.GRANTED);
        assertThat(jeton.getTimeStampToken().getTimeStampInfo().getPolicy().getId()).isEqualTo(POLITIQUE);

        Path dossier = Files.createTempDirectory("tsa-openssl");
        Files.write(dossier.resolve("document"), document);
        Files.write(dossier.resolve("reponse.tsr"), reponse.body());
        Process openssl = new ProcessBuilder("openssl", "ts", "-verify", "-data", dossier.resolve("document").toString(),
                "-in", dossier.resolve("reponse.tsr").toString(), "-CAfile", CERTIFICATS.fichier("ac.pem").toString())
                .redirectErrorStream(true).start();
        String sortie = new String(openssl.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(openssl.waitFor()).as(sortie).isZero();
        assertThat(sortie).contains("Verification: OK");
    }

    @Test
    void sha1_est_refuse_par_une_reponse_badAlg_du_protocole() throws Exception {
        HttpResponse<byte[]> reponse = tsa(demande(OIWObjectIdentifiers.idSHA1, new byte[20]).getEncoded(), "application/timestamp-query");
        assertThat(reponse.statusCode()).isEqualTo(200);
        TimeStampResponse refus = new TimeStampResponse(reponse.body());
        assertThat(refus.getStatus()).isEqualTo(PKIStatus.REJECTION);
        assertThat(refus.getFailInfo().intValue()).isEqualTo(PKIFailureInfo.badAlg);
    }

    @Test
    void une_demande_illisible_recoit_badDataFormat() throws Exception {
        TimeStampResponse refus = new TimeStampResponse(tsa("n'importe quoi".getBytes(StandardCharsets.UTF_8),
                "application/timestamp-query").body());
        assertThat(refus.getFailInfo().intValue()).isEqualTo(PKIFailureInfo.badDataFormat);
    }

    @Test
    void un_autre_type_de_contenu_rend_415_et_un_corps_trop_long_413() throws Exception {
        assertThat(tsa(new byte[10], "application/octet-stream").statusCode()).isEqualTo(415);
        assertThat(tsa(new byte[4097], "application/timestamp-query").statusCode()).isEqualTo(413);
        HttpResponse<byte[]> limite = tsa(new byte[4096], "application/timestamp-query");
        assertThat(limite.statusCode()).as("exactement la taille maximale : lue, puis refusée par le protocole").isEqualTo(200);
        assertThat(new TimeStampResponse(limite.body()).getFailInfo().intValue()).isEqualTo(PKIFailureInfo.badDataFormat);
    }

    @Test
    void la_tsa_repond_aussi_sur_le_connecteur_interne_de_la_plateforme() throws Exception {
        TimeStampRequest requete = demande(NISTObjectIdentifiers.id_sha512, new byte[64]);
        HttpResponse<byte[]> reponse = CERTIFICATS.client(CERTIFICATS.autorise).send(
                HttpRequest.newBuilder(URI.create("https://localhost:" + portInterne + "/tsa"))
                        .header("Content-Type", "application/timestamp-query")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(requete.getEncoded())).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(new TimeStampResponse(reponse.body()).getStatus()).isEqualTo(PKIStatus.GRANTED);
    }
}
