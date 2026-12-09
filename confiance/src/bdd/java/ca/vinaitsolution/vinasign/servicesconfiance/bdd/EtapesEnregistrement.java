package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.demande;
import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.depot;
import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.io.ByteArrayInputStream;
import java.security.KeyPair;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;

public class EtapesEnregistrement {

    private static final String SUJET = "CN=Cachet Clinique BDD, O=Clinique BDD, C=CA";

    @Autowired
    JdbcTemplate jdbc;

    @Value("${local.server.port}")
    int portInterne;

    private KeyPair cle;
    private String id;
    private Reponse reponse;

    private EnregistrementDEssai ra() throws Exception {
        return new EnregistrementDEssai(portInterne);
    }

    @Etantdonné("une demande de cachet d'organisation déposée par l'opérateur {string}")
    public void deposee(String demandeur) throws Exception {
        cle = EnregistrementDEssai.paire();
        Reponse depot = ra().deposer(depot("cachet-organisation", SUJET, demande(cle, cle), demandeur));
        assertThat(depot.statut()).isEqualTo(201);
        id = depot.texte("id");
    }

    @Quand("la plateforme dépose une demande de profil {string}")
    public void deposerProfil(String profil) throws Exception {
        KeyPair autre = EnregistrementDEssai.paire();
        reponse = ra().deposer(depot(profil, SUJET, demande(autre, autre), "op-dupuis"));
    }

    @Quand("l'opérateur {string} approuve la demande")
    public void approuver(String operateur) throws Exception {
        reponse = ra().approuver(id, operateur);
    }

    @Quand("l'opérateur {string} refuse la demande pour le motif {string}")
    public void refuser(String operateur, String motif) throws Exception {
        reponse = ra().refuser(id, operateur, motif);
    }

    @Alors("un cachet signé par l'AC Signatures est délivré pour la clé de la demande")
    public void cachetDelivre() throws Exception {
        assertThat(reponse.statut()).isEqualTo(200);
        X509Certificate cachet = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(
                new ByteArrayInputStream(Base64.getDecoder().decode(reponse.texte("certificat"))));
        cachet.verify(ChainePem.lire(ServiceEssai.CERTIFICATS.fichier("ac-signatures.pem")).get(0).getPublicKey());
        assertThat(cachet.getPublicKey()).isEqualTo(cle.getPublic());
    }

    @Alors("la demande est {string}")
    public void etat(String etat) throws Exception {
        assertThat(ra().lire(EnregistrementDEssai.RACINE + "/demandes/" + id).texte("etat")).isEqualTo(etat);
    }

    @Alors("la décision est refusée avec le statut {int}")
    @Alors("le dépôt est refusé avec le statut {int}")
    public void refusee(int statut) {
        assertThat(reponse.statut()).isEqualTo(statut);
        assertThat(reponse.texte("erreur")).isNotBlank();
    }

    @Alors("le journal trace le dépôt par {string} puis la décision par {string}, sans le sujet")
    public void journal(String demandeur, String approbateur) {
        var entrees = jdbc.queryForList("select acteur, details from journal_operation where objet = ? order by rang", "demande:" + id);
        assertThat(entrees).extracting(e -> e.get("acteur")).containsExactly("personnel:" + demandeur, "personnel:" + approbateur);
        assertThat(entrees).allSatisfy(e -> assertThat((String) e.get("details")).doesNotContain("Clinique"));
    }
}
