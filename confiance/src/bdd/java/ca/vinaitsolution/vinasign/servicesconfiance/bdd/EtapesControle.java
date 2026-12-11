package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.ConsulterCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.LireCrl;
import io.cucumber.java.fr.Alors;
import org.bouncycastle.asn1.ASN1GeneralizedTime;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.x509.Extension;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.security.cert.CertificateFactory;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;

/** Double contrôle (VS-156) et révocation (VS-174), par le connecteur interne en mTLS. */
public class EtapesControle {

    private static final String OPERATIONS = "/interne/v1/controle/operations";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EmettreCertificat emettre;

    @Autowired
    ConsulterCertificat registre;

    @Autowired
    LireCrl crl;

    @Value("${local.server.port}")
    int portInterne;

    private String autorite;
    private BigInteger numero;
    private String operation;
    private Reponse reponse;
    private Instant compromission;

    private EnregistrementDEssai client() throws Exception {
        return new EnregistrementDEssai(portInterne);
    }

    private void proposer(String nature, String proposeur, String motif) throws Exception {
        tenter(nature, proposeur, motif, null);
        assertThat(reponse.statut()).isEqualTo(201);
        operation = reponse.texte("id");
    }

    private void tenter(String nature, String proposeur, String motif, Instant dateCompromission) throws Exception {
        Map<String, String> parametres = new HashMap<>(Map.of("autorite", autorite, "numero", numero.toString(16)));
        if (motif != null) {
            parametres.put("motif", motif);
        }
        if (dateCompromission != null) {
            parametres.put("dateCompromission", dateCompromission.toString());
        }
        reponse = client().poster(OPERATIONS, Map.of("nature", nature, "parametres", parametres, "proposeur", proposeur));
    }

    private boolean dansLaCrl() throws Exception {
        X509CRL courante = (X509CRL) CertificateFactory.getInstance("X.509")
                .generateCRL(new ByteArrayInputStream(crl.courante(autorite).orElseThrow()));
        return courante.getRevokedCertificate(numero) != null;
    }

    @Etantdonné("les officiers de sécurité {string} et {string}, et l'auditeur {string}")
    public void habilites(String a, String b, String auditeur) {
        jdbc.update("insert into habilitation_operateur (operateur, role) values (?, 'officier-securite'), (?, 'officier-securite'), (?, 'auditeur') "
                + "on conflict do nothing", a, b, auditeur);
    }

    @Etantdonné("un certificat de cachet émis par l'AC {string}")
    public void emis(String ac) throws Exception {
        autorite = ac;
        byte[] der = emettre.emettre(new EmettreCertificat.Demande(ac, "cachet-organisation", "CN=Cachet BDD révocable, O=Essai",
                EnregistrementDEssai.paire().getPublic()));
        numero = ((X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der))).getSerialNumber();
    }

    @Quand("{string} propose la révocation de ce certificat pour le motif {string}")
    public void revocation(String proposeur, String motif) throws Exception {
        proposer("revocation-certificat", proposeur, motif);
    }

    @Quand("{string} propose la révocation de ce certificat pour le motif {string}, compromis depuis {int} heure(s)")
    public void revocationCompromise(String proposeur, String motif, int heures) throws Exception {
        compromission = Instant.now().minus(Duration.ofHours(heures)).truncatedTo(ChronoUnit.SECONDS);
        tenter("revocation-certificat", proposeur, motif, compromission);
        assertThat(reponse.statut()).isEqualTo(201);
        operation = reponse.texte("id");
    }

    @Quand("{string} tente de proposer la révocation de ce certificat pour le motif {string} sans date de compromission")
    public void revocationSansDate(String proposeur, String motif) throws Exception {
        tenter("revocation-certificat", proposeur, motif, null);
    }

    @Quand("{string} tente de proposer la révocation de ce certificat pour le motif {string}, compromis dans {int} heure(s)")
    public void revocationFuture(String proposeur, String motif, int heures) throws Exception {
        tenter("revocation-certificat", proposeur, motif, Instant.now().plus(Duration.ofHours(heures)));
    }

    @Alors("la proposition est refusée avec le statut {int} et le code {string}")
    public void propositionRefusee(int statut, String code) {
        assertThat(reponse.statut()).isEqualTo(statut);
        assertThat(reponse.texte("code")).isEqualTo(code);
    }

    @Alors("la CRL courante de l'AC {string} porte la date de compromission de ce certificat")
    public void dateDansLaCrl(String ac) throws Exception {
        assertThat(ac).isEqualTo(autorite);
        X509CRL courante = (X509CRL) CertificateFactory.getInstance("X.509")
                .generateCRL(new ByteArrayInputStream(crl.courante(autorite).orElseThrow()));
        byte[] extension = courante.getRevokedCertificate(numero).getExtensionValue(Extension.invalidityDate.getId());
        assertThat(ASN1GeneralizedTime.getInstance(ASN1OctetString.getInstance(extension).getOctets()).getDate().toInstant())
                .isEqualTo(compromission);
    }

    @Alors("la liste des opérations {string} de nature {string} donne cette opération en tête")
    public void enTeteDeListe(String etat, String nature) throws Exception {
        Reponse liste = client().lire(OPERATIONS + "?etat=" + etat + "&nature=" + nature);
        assertThat(liste.statut()).isEqualTo(200);
        assertThat(liste.corps().get(0).path("id").asString()).isEqualTo(operation);
        liste.corps().forEach(o -> assertThat(o.path("etat").asString()).isEqualTo(etat));
    }

    @Alors("la liste des opérations {string} de nature {string} ne contient pas cette opération")
    public void horsDeListe(String etat, String nature) throws Exception {
        Reponse liste = client().lire(OPERATIONS + "?etat=" + etat + "&nature=" + nature);
        liste.corps().forEach(o -> assertThat(o.path("id").asString()).isNotEqualTo(operation));
    }

    @Quand("{string} suspend d'urgence ce certificat")
    public void suspension(String proposeur) throws Exception {
        proposer("suspension-certificat", proposeur, null);
    }

    @Quand("{string} propose la levée de la suspension de ce certificat")
    public void levee(String proposeur) throws Exception {
        proposer("levee-suspension", proposeur, null);
    }

    @Quand("{string} approuve l'opération")
    public void approuve(String decideur) throws Exception {
        reponse = client().poster(OPERATIONS + "/" + operation + "/approbation", Map.of("decideur", decideur));
    }

    @Quand("{string} rejette l'opération")
    public void rejette(String decideur) throws Exception {
        reponse = client().poster(OPERATIONS + "/" + operation + "/rejet", Map.of("decideur", decideur));
    }

    @Alors("l'opération est à l'étape {string}")
    public void etape(String etat) throws Exception {
        assertThat(reponse.texte("etat")).isEqualTo(etat);
        assertThat(client().lire(OPERATIONS + "/" + operation).texte("etat")).isEqualTo(etat);
    }

    @Alors("la décision sur l'opération est refusée avec le statut {int}")
    public void refusee(int statut) {
        assertThat(reponse.statut()).isEqualTo(statut);
    }

    @Alors("le registre donne ce certificat en vigueur")
    public void enVigueur() {
        assertThat(registre.etat(autorite, numero).orElseThrow().revocation()).isEmpty();
    }

    @Alors("le registre donne ce certificat révoqué avec le code CRL {int}")
    public void revoque(int code) {
        assertThat(registre.etat(autorite, numero).orElseThrow().revocation().orElseThrow().codeCrl()).isEqualTo(code);
    }

    @Alors("la CRL courante de l'AC {string} liste ce certificat")
    public void liste(String ac) throws Exception {
        assertThat(ac).isEqualTo(autorite);
        assertThat(dansLaCrl()).isTrue();
    }

    @Alors("la CRL courante de l'AC {string} ne liste plus ce certificat")
    public void neListePlus(String ac) throws Exception {
        assertThat(ac).isEqualTo(autorite);
        assertThat(dansLaCrl()).isFalse();
    }
}
