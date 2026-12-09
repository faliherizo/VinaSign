package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import ca.vinaitsolution.vinasign.servicesconfiance.Pkilint;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Quand;
import java.io.ByteArrayInputStream;
import java.security.KeyPairGenerator;
import java.security.cert.CertPathValidator;
import java.security.cert.CertificateFactory;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bouncycastle.asn1.x509.Extension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

public class EtapesAutorite {

    @Autowired
    EmettreCertificat emettre;

    @Autowired
    JdbcTemplate jdbc;

    private long emissionsAvant;
    private X509Certificate certificat;
    private Throwable echec;

    private long emissions() {
        return jdbc.queryForObject("select count(*) from journal_operation where operation = 'certificat-emis'", Long.class);
    }

    @Quand("l'AC {string} émet un certificat de profil {string} pour {string}")
    public void emettre(String autorite, String profil, String sujet) throws Exception {
        emissionsAvant = emissions();
        var cle = KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic();
        echec = catchThrowable(() -> certificat = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(
                new ByteArrayInputStream(emettre.emettre(new EmettreCertificat.Demande(autorite, profil, sujet, cle)))));
    }

    @Alors("le certificat se valide sous l'AC d'essai")
    public void valide() throws Exception {
        assertThat(echec).isNull();
        X509Certificate ac = ChainePem.lire(ServiceEssai.CERTIFICATS.fichier("ac-signatures.pem")).get(0);
        PKIXParameters parametres = new PKIXParameters(Set.of(new TrustAnchor(ServiceEssai.CERTIFICATS.ac.certificat(), null)));
        parametres.setRevocationEnabled(false);
        CertPathValidator.getInstance("PKIX").validate(
                CertificateFactory.getInstance("X.509").generateCertPath(List.of(certificat, ac)), parametres);
    }

    @Alors("son usage étendu est l'horodatage seul, critique")
    public void horodatageCritique() throws Exception {
        assertThat(certificat.getExtendedKeyUsage()).containsExactly("1.3.6.1.5.5.7.3.8");
        assertThat(certificat.getCriticalExtensionOIDs()).contains(Extension.extendedKeyUsage.getId());
        assertThat(certificat.getExtensionValue(Extension.certificatePolicies.getId())).isNotNull();
    }

    @Alors("il porte les adresses de la CRL et du certificat de l'AC")
    public void adresses() {
        assertThat(new String(certificat.getExtensionValue(Extension.cRLDistributionPoints.getId()), java.nio.charset.StandardCharsets.ISO_8859_1))
                .contains("http://pki.exemple.ca/crl/signatures.crl");
        assertThat(new String(certificat.getExtensionValue(Extension.authorityInfoAccess.getId()), java.nio.charset.StandardCharsets.ISO_8859_1))
                .contains("http://pki.exemple.ca/ac/signatures.cer");
    }

    @Alors("pkilint ne relève aucune erreur")
    public void pkilint() throws Exception {
        assertThat(Pkilint.erreurs(certificat)).isEmpty();
    }

    @Alors("le journal consigne l'émission par {string} selon le profil {string}, sans le sujet")
    public void consignee(String autorite, String profil) {
        Map<String, Object> entree = jdbc.queryForMap(
                "select objet, details from journal_operation where operation = 'certificat-emis' order by rang desc limit 1");
        assertThat(entree.get("objet")).isEqualTo("certificat:" + certificat.getSerialNumber().toString(16));
        assertThat((String) entree.get("details")).contains("autorite=" + autorite).contains("profil=" + profil)
                .doesNotContain("VinaSign Time");
        assertThat(emissions()).isEqualTo(emissionsAvant + 1);
    }

    @Alors("l'émission est refusée : {string}")
    public void refusee(String motif) {
        assertThat(echec).isNotNull();
        assertThat(echec.getMessage()).containsIgnoringCase(motif);
    }

    @Alors("aucune émission n'est consignée")
    public void aucuneEmission() {
        assertThat(emissions()).isEqualTo(emissionsAvant);
    }
}
