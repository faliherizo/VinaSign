package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.demande;
import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Quand;
import java.io.ByteArrayInputStream;
import java.security.KeyPair;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;

/** Émission individuelle sans opérateur sur identité vérifiée (EmettreCertificatIndividuel, VS-173). */
public class EtapesCertificatIndividuel {

    private static final String SUJET = "CN=Signataire BDD, GIVENNAME=Signataire, SURNAME=BDD, C=CA";

    @Autowired
    JdbcTemplate jdbc;

    @Value("${local.server.port}")
    int portInterne;

    private KeyPair cle;
    private String verification;
    private Reponse reponse;

    @Quand("la plateforme demande un certificat individuel pour une identité vérifiée il y a {int} minute(s) au niveau {string}")
    public void demander(int minutes, String assurance) throws Exception {
        cle = EnregistrementDEssai.paire();
        verification = "verif-bdd-" + UUID.randomUUID();
        Map<String, Object> attestation = Map.of("fournisseur", "fournisseur-essai", "methode", "document-et-selfie", "assurance", assurance,
                "reference", verification, "verifieeLe", Instant.now().minus(Duration.ofMinutes(minutes)).toString());
        reponse = new EnregistrementDEssai(portInterne).poster(EnregistrementDEssai.RACINE + "/certificats-individuels",
                Map.of("autorite", "signatures", "profil", "certificat-individuel", "sujet", SUJET, "demandePkcs10", demande(cle, cle),
                        "attestation", attestation, "demandeur", "plateforme"));
    }

    @Alors("un certificat individuel signé par l'AC Signatures est délivré pour la clé de la demande, valide une heure au plus")
    public void delivre() throws Exception {
        assertThat(reponse.statut()).as(reponse.corps().toString()).isEqualTo(201);
        X509Certificate c = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(
                new ByteArrayInputStream(Base64.getDecoder().decode(reponse.texte("certificat"))));
        c.verify(ChainePem.lire(ServiceEssai.CERTIFICATS.fichier("ac-signatures.pem")).get(0).getPublicKey());
        assertThat(c.getPublicKey()).isEqualTo(cle.getPublic());
        assertThat(Duration.between(c.getNotBefore().toInstant(), c.getNotAfter().toInstant())).isLessThanOrEqualTo(Duration.ofHours(1));
    }

    @Alors("le journal trace l'émission individuelle avec la référence de la vérification, sans le sujet")
    public void trace() {
        String details = jdbc.queryForObject("select details from journal_operation where operation = 'certificat-individuel-emis' and objet = ?",
                String.class, "certificat:" + reponse.texte("numero"));
        assertThat(details).contains(verification).doesNotContain("Signataire BDD");
    }

    @Alors("l'émission individuelle est refusée avec le statut {int}")
    public void refusee(int statut) {
        assertThat(reponse.statut()).isEqualTo(statut);
    }
}
