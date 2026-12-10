package ca.vinaitsolution.vinasign.confiance;

import static org.junit.jupiter.api.Assertions.*;

import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.confiance.application.SignerAvecCertificatIndividuel;
import ca.vinaitsolution.vinasign.confiance.domain.AttestationIdentite;
import ca.vinaitsolution.vinasign.confiance.infrastructure.CertificatsIndividuelsConfiguration;
import ca.vinaitsolution.vinasign.signature.cle.JetonSoftHsm;
import tools.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.http.client.autoconfigure.HttpClientAutoConfiguration;
import org.springframework.boot.autoconfigure.ssl.SslAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.HttpClientErrorException;

/**
 * VS-173 — de bout en bout dans la plateforme : clé générée dans le module (SoftHSM2), demande PKCS#10 et attestation
 * d'identité transmises en mTLS à l'émission individuelle, signature par la clé certifiée, puis clé détruite.
 */
class CertificatsIndividuelsIntegreTest {

    private static AutoriteEnregistrementDEssai autorite;
    private static Path module;
    private static final AttestationIdentite ATTESTATION = new AttestationIdentite("fournisseur-essai", "document-et-selfie", "substantiel",
            "verif-42", Instant.parse("2026-12-06T12:00:00Z"));

    @BeforeAll
    static void demarrer() throws Exception {
        autorite = new AutoriteEnregistrementDEssai(Files.createTempDirectory("vs173-"));
        module = JetonSoftHsm.module("individuels", true, false);
    }

    @AfterAll
    static void arreter() {
        autorite.arreter();
    }

    @BeforeEach
    void emettre() {
        autorite.refusIndividuel = 0;
        autorite.autreCleIndividuelle = false;
    }

    private ApplicationContextRunner contexte(String actif) {
        String paquet = "spring.ssl.bundle.jks.confiance-essai.";
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SslAutoConfiguration.class, HttpClientAutoConfiguration.class, RestClientAutoConfiguration.class))
                .withUserConfiguration(CertificatsIndividuelsConfiguration.class)
                .withBean(GenerateurIdentifiant.class, () -> UUID::randomUUID)
                .withBean(Clock.class, Clock::systemUTC)
                .withPropertyValues("vinasign.confiance.individuels.actif=" + actif, "vinasign.confiance.individuels.url=" + autorite.url(),
                        "vinasign.confiance.individuels.paquet-ssl=confiance-essai", "vinasign.confiance.individuels.autorite=signatures",
                        "vinasign.confiance.individuels.profil=certificat-individuel", "vinasign.confiance.individuels.demandeur=plateforme",
                        "vinasign.confiance.individuels.module-pkcs11=" + module, "vinasign.confiance.individuels.pin=" + JetonSoftHsm.PIN,
                        paquet + "keystore.location=file:" + autorite.magasinClient, paquet + "keystore.password=" + AutoriteEnregistrementDEssai.MOT_DE_PASSE,
                        paquet + "keystore.type=PKCS12", paquet + "key.password=" + AutoriteEnregistrementDEssai.MOT_DE_PASSE,
                        paquet + "truststore.location=file:" + autorite.magasinConfiance,
                        paquet + "truststore.password=" + AutoriteEnregistrementDEssai.MOT_DE_PASSE, paquet + "truststore.type=PKCS12");
    }

    @Test
    void la_signature_se_verifie_avec_le_certificat_emis_sur_l_identite_verifiee() {
        contexte("true").run(ctx -> {
            SignerAvecCertificatIndividuel signer = ctx.getBean(SignerAvecCertificatIndividuel.class);
            byte[] donnees = "attributs signés du document".getBytes();
            int avant = autorite.individuelles.size();
            Object[] resultat = signer.executer("CN=Personne Essai, C=CA", ATTESTATION, s -> new Object[] {s.certificat(), s.signer(donnees)});

            X509Certificate certificat = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream((byte[]) resultat[0]));
            Signature verification = Signature.getInstance("SHA256withECDSA");
            verification.initVerify(certificat.getPublicKey());
            verification.update(donnees);
            assertTrue(verification.verify((byte[]) resultat[1]));

            JsonNode demande = autorite.individuelles.get(avant);
            assertTrue(AutoriteEnregistrementDEssai.signee(demande), "preuve de possession");
            assertEquals("signatures", demande.get("autorite").asString());
            assertEquals("certificat-individuel", demande.get("profil").asString());
            assertEquals("plateforme", demande.get("demandeur").asString());
            assertEquals("verif-42", demande.path("attestation").get("reference").asString());
            assertEquals("substantiel", demande.path("attestation").get("assurance").asString());
            assertEquals(ATTESTATION.verifieeLe(), Instant.parse(demande.path("attestation").get("verifieeLe").asString()));
        });
    }

    @Test
    void un_refus_de_l_autorite_ou_un_certificat_d_une_autre_cle_n_autorise_aucune_signature() {
        contexte("true").run(ctx -> {
            SignerAvecCertificatIndividuel signer = ctx.getBean(SignerAvecCertificatIndividuel.class);
            autorite.refusIndividuel = 422;
            assertThrows(HttpClientErrorException.UnprocessableContent.class,
                    () -> signer.executer("CN=Personne", ATTESTATION, s -> fail("aucune signature sans certificat")));
            autorite.refusIndividuel = 0;
            autorite.autreCleIndividuelle = true;
            IllegalStateException autreCle = assertThrows(IllegalStateException.class,
                    () -> signer.executer("CN=Personne", ATTESTATION, s -> fail("aucune signature avec le certificat d'une autre clé")));
            assertTrue(autreCle.getMessage().contains("ne porte pas la clé"), autreCle.getMessage());
        });
    }

    @Test
    void sans_activation_le_cas_d_usage_n_existe_pas_et_le_pin_n_est_jamais_trace() {
        contexte("false").run(ctx -> assertTrue(ctx.getBeansOfType(SignerAvecCertificatIndividuel.class).isEmpty()));
        var p = new CertificatsIndividuelsConfiguration.IndividuelsProprietes("https://confiance", "paquet", "signatures", "certificat-individuel",
                "plateforme", "/module.cfg", "secret-du-pin");
        assertFalse(p.toString().contains("secret-du-pin"));
        assertTrue(p.toString().contains("certificat-individuel"));
    }
}
