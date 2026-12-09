package ca.vinaitsolution.vinasign.confiance.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.confiance.application.SignerAvecCertificatIndividuel;
import ca.vinaitsolution.vinasign.confiance.infrastructure.http.EmissionIndividuelleHttp;
import ca.vinaitsolution.vinasign.confiance.infrastructure.pkcs11.ModuleCertificatsIndividuelsPkcs11;
import java.nio.file.Path;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Certificats individuels éphémères émis par l'AC Vina sur identité vérifiée (VS-173, VS-ADR-012), activés par
 * {@code vinasign.confiance.individuels.actif} : sans les services de confiance, le cas d'usage n'existe pas.
 */
@Configuration
@ConditionalOnProperty(prefix = "vinasign.confiance.individuels", name = "actif", havingValue = "true")
@EnableConfigurationProperties(CertificatsIndividuelsConfiguration.IndividuelsProprietes.class)
public class CertificatsIndividuelsConfiguration {

    /**
     * @param url          adresse du connecteur interne des services de confiance
     * @param paquetSsl    paquet SSL du certificat client de la plateforme (mTLS)
     * @param autorite     AC émettrice des certificats individuels
     * @param profil       profil du certificat individuel éphémère
     * @param demandeur    identifiant opaque de la plateforme au journal des services de confiance
     * @param modulePkcs11 fichier de configuration SunPKCS11 du module des clés éphémères
     * @param pin          PIN du module, par l'environnement ou Key Vault
     */
    @ConfigurationProperties("vinasign.confiance.individuels")
    public record IndividuelsProprietes(String url, String paquetSsl, String autorite, String profil, String demandeur,
                                        String modulePkcs11, String pin) {

        /** Sans le PIN : rien de sensible dans une trace. */
        @Override
        public String toString() {
            return "IndividuelsProprietes[url=" + url + ", autorite=" + autorite + ", profil=" + profil + "]";
        }
    }

    @Bean
    SignerAvecCertificatIndividuel signerAvecCertificatIndividuel(IndividuelsProprietes p, RestClient.Builder client, SslBundles paquets,
                                                                  GenerateurIdentifiant identifiants, Clock horloge) {
        var settings = ClientHttpRequestFactorySettings.defaults().withSslBundle(paquets.getBundle(p.paquetSsl()));
        var emission = new EmissionIndividuelleHttp(client.baseUrl(p.url()).requestFactory(ClientHttpRequestFactoryBuilder.detect().build(settings))
                .build(), new EmissionIndividuelleHttp.Profil(p.autorite(), p.profil(), p.demandeur()));
        return new SignerAvecCertificatIndividuel(new ModuleCertificatsIndividuelsPkcs11(Path.of(p.modulePkcs11()), p.pin().toCharArray(), horloge),
                emission, identifiants);
    }
}
