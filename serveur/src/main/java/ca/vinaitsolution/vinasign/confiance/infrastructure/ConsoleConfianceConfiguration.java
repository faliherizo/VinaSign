package ca.vinaitsolution.vinasign.confiance.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ConsulterJournalConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.DeciderRevocation;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.DemanderRevocation;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ExploitationConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.LireReferentielsConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OperateurCourant;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OuvrirIncidentConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SuivreIncidentsConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SuivreRevocations;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SuperviserConfiance;
import ca.vinaitsolution.vinasign.confiance.infrastructure.http.ConsoleConfianceHttp;
import ca.vinaitsolution.vinasign.confiance.infrastructure.http.SupervisionConfianceHttp;
import ca.vinaitsolution.vinasign.confiance.infrastructure.jdbc.AnnuaireOperateursJdbc;
import ca.vinaitsolution.vinasign.confiance.infrastructure.securite.ProfilActeurJeton;
import java.time.Clock;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

/**
 * Console d'exploitation de la confiance (VS-ADR-016), activée par {@code vinasign.confiance.console.actif} : sans
 * services de confiance raccordés (poste, démonstration), ses routes répondent « introuvable » avec un type stable.
 */
@Configuration
@ConditionalOnProperty(prefix = "vinasign.confiance.console", name = "actif", havingValue = "true")
@EnableConfigurationProperties(ConsoleConfianceConfiguration.ConsoleProprietes.class)
public class ConsoleConfianceConfiguration {

    /**
     * @param paquetSsl    paquet SSL ({@code spring.ssl.bundle}) du certificat client de la plateforme (mTLS)
     * @param sites        connecteur interne de chaque site, dans l'ordre d'affichage ; le premier sert les décisions
     * @param referentiels référentiels des services offerts à la console
     */
    @ConfigurationProperties("vinasign.confiance.console")
    public record ConsoleProprietes(String paquetSsl, List<Site> sites, Set<String> referentiels) {

        public record Site(String code, String url) {
        }

        public ConsoleProprietes {
            if (sites == null || sites.isEmpty()) {
                throw new IllegalArgumentException("vinasign.confiance.console.sites : au moins un site des services de confiance.");
            }
            if (sites.stream().map(Site::code).distinct().count() != sites.size()) {
                throw new IllegalArgumentException("vinasign.confiance.console.sites : chaque site porte un code distinct.");
            }
            referentiels = referentiels == null ? Set.of() : Set.copyOf(new HashSet<>(referentiels));
        }
    }

    /** Client mTLS de chaque site, sous son code, dans l'ordre de la configuration ; le premier sert les décisions. */
    public record ClientsConfiance(Map<String, RestClient> sites, Set<String> referentiels) {

        RestClient primaire() {
            return sites.values().iterator().next();
        }
    }

    @Bean
    ClientsConfiance clientsConfiance(ConsoleProprietes p, RestClient.Builder client, SslBundles paquets) {
        Map<String, RestClient> sites = new LinkedHashMap<>();
        p.sites().forEach(s -> sites.put(s.code(), client(client.clone(), s.url(), paquets, p.paquetSsl())));
        return new ClientsConfiance(sites, p.referentiels());
    }

    @Bean
    AnnuaireOperateursJdbc annuaireOperateurs(JdbcClient jdbc, Clock horloge) {
        return new AnnuaireOperateursJdbc(jdbc, horloge);
    }

    @Bean
    OperateurCourant operateurCourant(ActeurCourant acteur, AnnuaireOperateursJdbc annuaire) {
        return new OperateurCourant(acteur, new ProfilActeurJeton(), annuaire);
    }

    @Bean
    ExploitationConfiance exploitationConfiance(ClientsConfiance clients, AnnuaireOperateursJdbc annuaire, OperateurCourant operateur, Clock horloge) {
        ConsoleConfianceHttp services = new ConsoleConfianceHttp(clients.primaire());
        return new ExploitationConfiance(new SuperviserConfiance(new SupervisionConfianceHttp(clients.sites(), horloge)),
                new SuivreRevocations(new SuivreRevocations.Services(services, services, annuaire), operateur),
                new DemanderRevocation(services, operateur), new DeciderRevocation(services, operateur),
                new ConsulterJournalConfiance(services, annuaire), new LireReferentielsConfiance(services, clients.referentiels()),
                new OuvrirIncidentConfiance(services, operateur), new SuivreIncidentsConfiance(services, annuaire, operateur));
    }

    static RestClient client(RestClient.Builder builder, String url, SslBundles paquets, String paquet) {
        var settings = HttpClientSettings.defaults().withSslBundle(paquets.getBundle(paquet));
        return builder.baseUrl(url).requestFactory(ClientHttpRequestFactoryBuilder.detect().build(settings)).build();
    }
}
