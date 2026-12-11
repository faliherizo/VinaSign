package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.cert.CertPathValidator;
import java.security.cert.CertificateFactory;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bouncycastle.asn1.ASN1IA5String;
import org.bouncycastle.asn1.x509.AccessDescription;
import org.bouncycastle.asn1.x509.AuthorityInformationAccess;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils;
import org.springframework.beans.factory.annotation.Autowired;

/** VS-175 : un vérificateur ne connaît que les adresses publiées ; l'hôte public de production est remplacé par le connecteur public. */
public class EtapesPublication {

    @Autowired
    EmettreCertificat emettre;
    @Autowired
    ConnecteurPublic connecteurPublic;
    @Autowired
    ObjectMapper json;

    private X509Certificate certificat;
    private X509Certificate ac;
    private X509Certificate racine;
    private HttpResponse<byte[]> reponse;

    private HttpResponse<byte[]> telecharger(String chemin) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + connecteurPublic.port() + chemin)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static X509Certificate x509(byte[] der) throws Exception {
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
    }

    @Etantdonné("un certificat de TSA émis par l'AC {string} en ligne")
    public void emis(String autorite) throws Exception {
        var cle = KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic();
        certificat = x509(emettre.emettre(new EmettreCertificat.Demande(autorite, "tsa", "CN=TSA publication BDD", cle)));
    }

    @Quand("un vérificateur suit l'adresse AIA de ce certificat")
    public void suivreAia() throws Exception {
        AuthorityInformationAccess aia = AuthorityInformationAccess.getInstance(JcaX509ExtensionUtils.parseExtensionValue(
                certificat.getExtensionValue(Extension.authorityInfoAccess.getId())));
        AccessDescription emettrice = aia.getAccessDescriptions()[0];
        assertThat(emettrice.getAccessMethod()).isEqualTo(AccessDescription.id_ad_caIssuers);
        String adresse = ASN1IA5String.getInstance(emettrice.getAccessLocation().getName()).getString();
        ac = x509(telecharger(URI.create(adresse).getPath()).body());
        assertThat(ac.getSubjectX500Principal()).isEqualTo(certificat.getIssuerX500Principal());
    }

    @Quand("il télécharge la racine Vina publiée")
    public void racine() throws Exception {
        racine = x509(telecharger("/ac/racine.cer").body());
    }

    @Alors("l'empreinte de la racine téléchargée est celle que Vina publie")
    public void empreinte() throws Exception {
        List<Map<String, String>> publiees = json.readValue(telecharger("/ac/empreintes").body(), new TypeReference<>() { });
        String calculee = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(racine.getEncoded()));
        assertThat(publiees).filteredOn(ac -> "racine".equals(ac.get("code"))).singleElement()
                .satisfies(ac -> assertThat(ac.get("empreinteSha256")).isEqualTo(calculee));
    }

    @Alors("le chemin du certificat jusqu'à cette racine est valide")
    public void chemin() throws Exception {
        PKIXParameters parametres = new PKIXParameters(Set.of(new TrustAnchor(racine, null)));
        parametres.setRevocationEnabled(false);
        CertPathValidator.getInstance("PKIX").validate(
                CertificateFactory.getInstance("X.509").generateCertPath(List.of(certificat, ac)), parametres);
    }

    @Quand("un vérificateur télécharge la politique {string}")
    public void politique(String code) throws Exception {
        reponse = telecharger("/politiques/" + code + ".pdf");
    }

    @Alors("il reçoit un document PDF")
    public void pdf() {
        assertThat(reponse.statusCode()).isEqualTo(200);
        assertThat(reponse.headers().firstValue("Content-Type")).hasValue("application/pdf");
        assertThat(new String(reponse.body(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Quand("un vérificateur consulte l'inventaire des politiques publiées")
    public void inventaire() throws Exception {
        reponse = telecharger("/politiques");
    }

    @Alors("la politique {string} y figure avec sa version et l'empreinte du PDF servi")
    public void politiqueInventoriee(String code) throws Exception {
        assertThat(reponse.statusCode()).isEqualTo(200);
        List<Map<String, Object>> politiques = json.readValue(reponse.body(), new TypeReference<>() { });
        byte[] pdf = telecharger("/politiques/" + code + ".pdf").body();
        String empreinte = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(pdf));
        assertThat(politiques).filteredOn(p -> code.equals(p.get("code"))).singleElement().satisfies(p -> {
            assertThat(p.get("version")).isNotNull();
            assertThat(p.get("empreinteSha256")).isEqualTo(empreinte);
            assertThat(p.get("taille")).isEqualTo(pdf.length);
        });
    }
}
