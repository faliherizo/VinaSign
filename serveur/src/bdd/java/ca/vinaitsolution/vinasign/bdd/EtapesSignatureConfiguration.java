package ca.vinaitsolution.vinasign.bdd;

import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;

/**
 * Cachet d'essai des scénarios d'enveloppe et de signature : un magasin PKCS#12 généré à l'exécution (aucune clé dans
 * le dépôt), comme dans les tests d'API. Sans lui, la finalisation, le certificat, le dossier de preuve, l'ancrage et la
 * signature d'empreinte n'ont rien pour sceller. L'ancrage couvre le journal jusqu'à l'instant présent (marge nulle) :
 * un scénario ancre ce qu'il vient d'écrire.
 */
@TestConfiguration(proxyBeanMethods = false)
public class EtapesSignatureConfiguration {

    @Bean
    DynamicPropertyRegistrar cachetDEssai() {
        String motDePasse = UUID.randomUUID().toString();
        Path magasin;
        try {
            magasin = Certificats.magasin(Files.createTempDirectory("cachet-bdd"), "RSA", motDePasse.toCharArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return r -> {
            r.add("vinasign.cachet.fournisseur", () -> "pkcs12");
            r.add("vinasign.cachet.magasin", magasin::toString);
            r.add("vinasign.cachet.mot-de-passe", () -> motDePasse);
            r.add("vinasign.preuve.ancrage.marge", () -> "PT0S");
        };
    }
}
