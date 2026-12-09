package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.confiance.AutoriteEnregistrementDEssai;
import ca.vinaitsolution.vinasign.confiance.application.SignerAvecCertificatIndividuel;
import ca.vinaitsolution.vinasign.confiance.domain.AttestationIdentite;
import ca.vinaitsolution.vinasign.signature.cle.JetonSoftHsm;
import com.fasterxml.jackson.databind.JsonNode;
import io.cucumber.java.After;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.Security;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Signature par certificat individuel éphémère (SignerAvecCertificatIndividuel, VS-173). Le connecteur interne d'essai
 * est celui des cachets d'organisation ; les clés éphémères vivent dans un jeton SoftHSM2 qui leur est propre.
 */
public class EtapesCertificatIndividuel {

    /** Jeton des clés éphémères (l'activation est dans {@link ContexteBdd}). */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Module {

        static final Path JETON;

        static {
            try {
                JETON = JetonSoftHsm.module("bdd-individuels", true, false);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        @Bean
        DynamicPropertyRegistrar bddCertificatsIndividuels() {
            return r -> {
                r.add("vinasign.confiance.individuels.url", EtapesCachetOrganisation.Autorite.CONNECTEUR::url);
                r.add("vinasign.confiance.individuels.paquet-ssl", () -> "confiance-bdd");
                r.add("vinasign.confiance.individuels.module-pkcs11", JETON::toString);
                r.add("vinasign.confiance.individuels.pin", () -> JetonSoftHsm.PIN);
            };
        }
    }

    @Autowired
    SignerAvecCertificatIndividuel signer;

    private final List<String> etiquettes = new ArrayList<>();
    private AttestationIdentite attestation;
    private int recuesAvant;
    private byte[] certificat;
    private byte[] signature;
    private final byte[] donnees = ("attributs signés " + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8);

    @After("@VS-173")
    public void retablir() {
        EtapesCachetOrganisation.Autorite.CONNECTEUR.refusIndividuel = 0;
    }

    @Etantdonné("un signataire dont l'identité a été vérifiée au niveau {string}")
    public void verifie(String assurance) {
        attestation = new AttestationIdentite("fournisseur-essai", "document-et-selfie", assurance, "verif-bdd-" + UUID.randomUUID(), Instant.now());
        recuesAvant = EtapesCachetOrganisation.Autorite.CONNECTEUR.individuelles.size();
    }

    @Etantdonné("l'autorité refuse l'émission individuelle")
    public void refus() {
        EtapesCachetOrganisation.Autorite.CONNECTEUR.refusIndividuel = 422;
    }

    @Quand("la plateforme signe pour lui avec un certificat individuel")
    public void signer() {
        try {
            signature = signer.executer("CN=Signataire BDD, C=CA", attestation, s -> {
                certificat = s.certificat();
                return s.signer(donnees);
            });
        } catch (RuntimeException refus) {
            signature = null;
        }
    }

    @Alors("la signature se vérifie avec le certificat émis à son nom")
    public void verifiee() throws Exception {
        X509Certificate x509 = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(certificat));
        assertThat(x509.getSubjectX500Principal().getName()).contains("CN=Signataire BDD");
        Signature v = Signature.getInstance("SHA256withECDSA");
        v.initVerify(x509.getPublicKey());
        v.update(donnees);
        assertThat(v.verify(signature)).isTrue();
    }

    @Alors("l'autorité a reçu l'attestation de la vérification avec une preuve de possession de la clé")
    public void attestationRecue() throws Exception {
        List<JsonNode> recues = EtapesCachetOrganisation.Autorite.CONNECTEUR.individuelles;
        JsonNode demande = recues.get(recues.size() - 1);
        assertThat(recues).hasSize(recuesAvant + 1);
        assertThat(demande.path("attestation").path("reference").asText()).isEqualTo(attestation.reference());
        assertThat(AutoriteEnregistrementDEssai.signee(demande)).isTrue();
    }

    @Alors("aucune signature n'est produite")
    public void aucune() {
        assertThat(signature).isNull();
    }

    @Alors("la clé a été détruite dans le module")
    public void detruite() throws Exception {
        KeyStore jeton = KeyStore.getInstance("PKCS11", Security.getProvider("SunPKCS11").configure(Module.JETON.toString()));
        jeton.load(null, JetonSoftHsm.PIN.toCharArray());
        assertThat(java.util.Collections.list(jeton.aliases())).noneMatch(a -> a.startsWith("individuel-"));
    }
}
