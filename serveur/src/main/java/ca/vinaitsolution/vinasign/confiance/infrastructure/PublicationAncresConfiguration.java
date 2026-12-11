package ca.vinaitsolution.vinasign.confiance.infrastructure;

import ca.vinaitsolution.vinasign.confiance.application.ConsulterAncresPubliees;
import ca.vinaitsolution.vinasign.confiance.application.port.PublicationAncres;
import ca.vinaitsolution.vinasign.confiance.infrastructure.http.PublicationAncresHttp;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Page publique des ancres de confiance (VS-175). L'adaptateur est choisi par la configuration : sans adresse du
 * connecteur public des services de confiance ({@code vinasign.confiance.publication.url}), la plateforme n'en lit rien
 * et la page dit que les ancres ne sont pas encore publiées.
 */
@Configuration
@EnableConfigurationProperties(PublicationAncresConfiguration.PublicationProprietes.class)
public class PublicationAncresConfiguration {

    /**
     * @param url             connecteur public des services de confiance, tel que la plateforme l'atteint (réseau interne
     *                        possible) ; absente : aucun service relié
     * @param adressePublique base des liens de téléchargement offerts aux navigateurs, celle que portent les certificats
     *                        (AIA, CDP) ; absente : {@code url}
     * @param cache           durée de conservation d'une lecture réussie
     * @param delai           délai de connexion et de lecture de chaque appel au service
     */
    @ConfigurationProperties("vinasign.confiance.publication")
    public record PublicationProprietes(URI url, URI adressePublique, Duration cache, Duration delai) {

        public PublicationProprietes {
            cache = cache == null ? Duration.ofMinutes(5) : cache;
            delai = delai == null ? Duration.ofSeconds(5) : delai;
        }
    }

    @Bean
    PublicationAncres publicationAncres(PublicationProprietes p, RestClient.Builder client, Clock horloge) {
        if (p.url() == null || p.url().toString().isBlank()) {
            return Optional::empty;
        }
        var reglages = HttpClientSettings.defaults().withTimeouts(p.delai(), p.delai());
        RestClient connecteurPublic = client.clone().baseUrl(p.url().toString())
                .requestFactory(ClientHttpRequestFactoryBuilder.detect().build(reglages)).build();
        URI liens = p.adressePublique() == null || p.adressePublique().toString().isBlank() ? p.url() : p.adressePublique();
        return new PublicationAncresEnCache(new PublicationAncresHttp(connecteurPublic, liens), p.cache(), horloge);
    }

    @Bean
    ConsulterAncresPubliees consulterAncresPubliees(PublicationAncres publication) {
        return new ConsulterAncresPubliees(publication);
    }
}
