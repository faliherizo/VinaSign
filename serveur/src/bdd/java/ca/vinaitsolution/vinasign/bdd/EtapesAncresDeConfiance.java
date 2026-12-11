package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import ca.vinaitsolution.vinasign.confiance.application.port.PublicationAncres;
import ca.vinaitsolution.vinasign.confiance.infrastructure.http.PublicationAncresHttp;
import ca.vinaitsolution.vinasign.support.ServiceConfianceDEssai;
import io.cucumber.java.Before;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.net.URI;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/**
 * Ancres de confiance publiées (ConsulterAncresPubliees, VS-175). L'adaptateur HTTP réel lit un connecteur public
 * d'essai ; la configuration de la plateforme étant fixée au démarrage, chaque scénario choisit ici ce qui est relié.
 */
public class EtapesAncresDeConfiance {

    /** Adaptateur relié pour le scénario en cours : aucun service par défaut, comme la démonstration. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Publication {

        static final AtomicReference<PublicationAncres> RELIEE = new AtomicReference<>(Optional::empty);

        @Bean
        @Primary
        PublicationAncres publicationAncresDEssai() {
            return () -> RELIEE.get().lire();
        }
    }

    private static ServiceConfianceDEssai service;

    @Autowired
    Api api;

    @Before
    public void aucunServiceRelie() {
        Publication.RELIEE.set(Optional::empty);
    }

    private static synchronized ServiceConfianceDEssai service() throws Exception {
        if (service == null) {
            service = new ServiceConfianceDEssai();
        }
        return service;
    }

    @Etantdonné("des services de confiance qui publient leurs ancres à l'adresse publique {string}")
    public void publient(String adressePublique) throws Exception {
        service().panne(false);
        Publication.RELIEE.set(new PublicationAncresHttp(RestClient.builder().baseUrl(service().adresse().toString()).build(),
                URI.create(adressePublique)));
    }

    @Etantdonné("aucun service de confiance relié à la plateforme")
    public void aucun() {
        Publication.RELIEE.set(Optional::empty);
    }

    @Etantdonné("des services de confiance qui ne répondent pas")
    public void enPanne() throws Exception {
        publient("https://pki.exemple.ca");
        service().panne(true);
    }

    @Quand("un visiteur sans compte consulte les ancres de confiance")
    public void consulter() throws Exception {
        api.executer(get("/api/v1/trust-anchors"));
    }

    @Alors("le certificat {string} est publié avec son empreinte SHA-256 et le lien {string}")
    public void certificat(String code, String lien) throws Exception {
        assertThat(api.corps().get("publiees").asBoolean()).isTrue();
        JsonNode c = premier(api.corps().get("certificats"), "code", code);
        assertThat(c.get("empreinteSha256").asString()).matches("[0-9a-f]{64}");
        assertThat(c.get("fichier").get("adresse").asString()).isEqualTo(lien);
    }

    @Alors("la liste de révocation de {string} annonce sa prochaine mise à jour")
    public void revocation(String autorite) throws Exception {
        JsonNode r = premier(api.corps().get("revocations"), "autorite", autorite);
        assertThat(java.time.Instant.parse(r.get("prochaineMiseAJour").asString())).isAfter(java.time.Instant.now());
    }

    @Alors("la politique {string} est publiée en version {string}")
    public void politique(String code, String version) throws Exception {
        assertThat(premier(api.corps().get("politiques"), "code", code).get("version").asString()).isEqualTo(version);
    }

    @Alors("les ancres sont annoncées comme non encore publiées")
    public void nonPubliees() throws Exception {
        assertThat(api.corps().get("publiees").asBoolean()).isFalse();
        assertThat(api.corps().get("certificats").size()).isZero();
    }

    private static JsonNode premier(JsonNode liste, String champ, String valeur) {
        for (JsonNode n : liste) {
            if (valeur.equals(n.get(champ).asString())) {
                return n;
            }
        }
        throw new AssertionError("« " + valeur + " » absent de " + liste);
    }
}
