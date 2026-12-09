package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.CrlDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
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
import org.bouncycastle.asn1.ASN1IA5String;
import org.bouncycastle.asn1.x509.CRLDistPoint;
import org.bouncycastle.asn1.x509.CRLNumber;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** VS-181 : CRL publiées par une AC en ligne du service d'essai, téléchargées sur le connecteur public. */
public class EtapesCrl {

    @Autowired
    EmettreCertificat emettre;
    @Autowired
    ConnecteurPublic connecteurPublic;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ApplicationContext contexte;

    private X509Certificate certificat;
    private CrlPubliee precedente;
    private CrlPubliee publiee;
    private HttpResponse<byte[]> reponse;

    @Etantdonné("un certificat émis par l'AC {string} puis révoqué pour le motif {string}")
    public void revoque(String autorite, String motif) throws Exception {
        var cle = KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic();
        certificat = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(
                emettre.emettre(new EmettreCertificat.Demande(autorite, "tsa", "CN=VinaSign Time CRL BDD,O=Vina IT Solution,C=CA", cle))));
        jdbc.update("update certificat_emis set revoque_le = now(), motif_revocation = ? where autorite = ? and numero = ?",
                motif, autorite, certificat.getSerialNumber().toString(16));
    }

    @Quand("l'AC {string} publie sa CRL")
    public void publier(String autorite) {
        precedente = publiee;
        publiee = CrlDEssai.publier(contexte, autorite);
    }

    @Quand("un vérificateur télécharge la CRL à l'adresse que porte ce certificat")
    public void telechargerParLeCertificat() throws Exception {
        CRLDistPoint points = CRLDistPoint.getInstance(JcaX509ExtensionUtils.parseExtensionValue(
                certificat.getExtensionValue(Extension.cRLDistributionPoints.getId())));
        String adresse = ASN1IA5String.getInstance(GeneralNames.getInstance(points.getDistributionPoints()[0]
                .getDistributionPoint().getName()).getNames()[0].getName()).getString();
        // L'hôte public de production n'existe pas ici : seul le chemin est servi, par le connecteur public.
        telecharger(URI.create(adresse).getPath());
    }

    @Quand("un vérificateur télécharge la CRL de l'AC {string}")
    public void telechargerPourAc(String autorite) throws Exception {
        telecharger("/crl/" + autorite + ".crl");
    }

    private void telecharger(String chemin) throws Exception {
        reponse = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + connecteurPublic.port() + chemin)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    @Alors("openssl vérifie la signature de la CRL avec le certificat de l'AC")
    public void opensslVerifie() throws Exception {
        assertThat(reponse.statusCode()).isEqualTo(200);
        Path dossier = Files.createTempDirectory("crl-bdd");
        Files.write(dossier.resolve("crl.der"), reponse.body());
        X509Certificate ac = ChainePem.lire(ServiceEssai.CERTIFICATS.fichier("ac-signatures.pem")).get(0);
        Files.writeString(dossier.resolve("ac.pem"), CertificatsDEssai.pem(ac));
        Process openssl = new ProcessBuilder("openssl", "crl", "-inform", "DER", "-in", dossier.resolve("crl.der").toString(),
                "-CAfile", dossier.resolve("ac.pem").toString(), "-verify", "-text", "-noout").redirectErrorStream(true).start();
        String sortie = new String(openssl.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(openssl.waitFor()).as(sortie).isZero();
        assertThat(sortie).contains("verify OK");
    }

    @Alors("la CRL liste ce certificat avec le motif {string}")
    public void listee(String motif) throws Exception {
        var entree = CrlDEssai.lire(reponse.body()).getRevokedCertificate(certificat.getSerialNumber());
        assertThat(entree).isNotNull();
        assertThat(entree.getRevocationReason().name()).isEqualTo(motif.toUpperCase().replace(' ', '_'));
    }

    @Alors("la CRL servie porte le numéro suivant celui de la publication précédente")
    public void numero() throws Exception {
        assertThat(publiee.numero()).isEqualTo(precedente.numero() + 1);
        telechargerPourAc("signatures");
        byte[] extension = CrlDEssai.lire(reponse.body()).getExtensionValue(Extension.cRLNumber.getId());
        assertThat(CRLNumber.getInstance(JcaX509ExtensionUtils.parseExtensionValue(extension))
                .getCRLNumber()).isEqualTo(BigInteger.valueOf(publiee.numero()));
    }

    @Alors("le point de distribution répond {int}")
    public void statut(int attendu) {
        assertThat(reponse.statusCode()).isEqualTo(attendu);
    }
}
