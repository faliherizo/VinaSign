package ca.vinaitsolution.vinasign.confiance.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis;
import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.confiance.application.CachetsEnService;
import ca.vinaitsolution.vinasign.confiance.application.DeciderCachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.DemanderCachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.DossierCachet;
import ca.vinaitsolution.vinasign.confiance.application.SuivreCachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.infrastructure.exploitation.AlertesCachetMetriques;
import ca.vinaitsolution.vinasign.confiance.infrastructure.http.AutoriteEnregistrementHttp;
import ca.vinaitsolution.vinasign.confiance.infrastructure.jdbc.AnnuaireOperateursJdbc;
import ca.vinaitsolution.vinasign.confiance.infrastructure.pkcs11.ModuleCachetsPkcs11;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClient;

/**
 * Cachets des organisations émis par l'AC Vina (VS-171), activés par {@code vinasign.confiance.cachets.actif} : sans les
 * services de confiance (poste de développement, environnements qui n'en ont pas), aucune demande n'est enregistrée et
 * aucune tâche ne tourne.
 */
@Configuration
@ConditionalOnProperty(prefix = "vinasign.confiance.cachets", name = "actif", havingValue = "true")
@EnableConfigurationProperties(CachetsOrganisationConfiguration.CachetsProprietes.class)
public class CachetsOrganisationConfiguration {

    /**
     * @param url             adresse du connecteur interne des services de confiance
     * @param paquetSsl       paquet SSL ({@code spring.ssl.bundle}) du certificat client de la plateforme et de l'ancre du
     *                        connecteur interne (mTLS)
     * @param autorite        AC émettrice des cachets, chez les services de confiance
     * @param profil          profil de certificat du cachet d'organisation
     * @param renouvellement  préavis de renouvellement avant l'échéance
     * @param alerte          délai avant l'échéance où un cachet sans successeur émis est signalé
     * @param modulePkcs11    fichier de configuration SunPKCS11 du module des clés de cachet
     * @param pin             PIN du module, par l'environnement ou Key Vault
     * @param chaineAutorite  certificats PEM de l'AC émettrice puis de la racine, joints à chaque signature par un cachet
     *                        d'organisation ; publics, publiés par les services de confiance (VS-175)
     */
    @ConfigurationProperties("vinasign.confiance.cachets")
    public record CachetsProprietes(String url, String paquetSsl, String autorite, String profil, Duration renouvellement, Duration alerte,
                                    String modulePkcs11, String pin, String chaineAutorite) {

        /** Sans le PIN : rien de sensible dans une trace. */
        @Override
        public String toString() {
            return "CachetsProprietes[url=" + url + ", autorite=" + autorite + ", profil=" + profil + "]";
        }
    }

    @Bean
    DemanderCachetOrganisation demanderCachetOrganisation(CachetsOrganisation cachets, GenerateurIdentifiant identifiants, Clock horloge) {
        return new DemanderCachetOrganisation(cachets, identifiants, horloge);
    }

    @Bean
    SuivreCachetsOrganisation suivreCachetsOrganisation(CachetsOrganisation cachets, CachetsProprietes p, ModuleCachetsPkcs11 module,
                                                        AutoriteEnregistrementHttp autorite, MeterRegistry metriques,
                                                        GenerateurIdentifiant identifiants, Clock horloge) {
        return new SuivreCachetsOrganisation(cachets, new SuivreCachetsOrganisation.Services(module, autorite), new AlertesCachetMetriques(metriques),
                new SuivreCachetsOrganisation.Delais(p.renouvellement(), p.alerte()), new SuivreCachetsOrganisation.Outils(identifiants, horloge));
    }

    /** Connecteur interne de l'autorité d'enregistrement, en mTLS : dépôt et suivi par la tâche, décisions des opérateurs. */
    @Bean
    AutoriteEnregistrementHttp autoriteEnregistrement(CachetsProprietes p, RestClient.Builder client, SslBundles paquets) {
        var settings = HttpClientSettings.defaults().withSslBundle(paquets.getBundle(p.paquetSsl()));
        return new AutoriteEnregistrementHttp(client.baseUrl(p.url()).requestFactory(ClientHttpRequestFactoryBuilder.detect().build(settings))
                .build(), new AutoriteEnregistrementHttp.Profil(p.autorite(), p.profil()));
    }

    /**
     * Décisions des opérateurs d'enregistrement, depuis la console et le portail (VS-172) ; le nom du demandeur vient de
     * l'annuaire du personnel tenu par la console (table {@code operateur_plateforme}).
     */
    @Bean
    DeciderCachetOrganisation deciderCachetOrganisation(CachetsOrganisation cachets, AutoriteEnregistrementHttp autorite, ActeurCourant acteur,
                                                        CachetsProprietes p, JdbcClient jdbc, Clock horloge) {
        return new DeciderCachetOrganisation(cachets, autorite, acteur, new DeciderCachetOrganisation.Presentation(
                new DossierCachet.Emission(p.autorite(), p.profil()), new AnnuaireOperateursJdbc(jdbc, horloge)));
    }

    /** Un seul module ouvert : le suivi y génère les clés, la signature s'en sert. */
    @Bean
    ModuleCachetsPkcs11 moduleCachets(CachetsProprietes p, Clock horloge) {
        return new ModuleCachetsPkcs11(Path.of(p.modulePkcs11()), p.pin().toCharArray(), horloge);
    }

    /** Cachet en service de chaque organisation, lu par la signature (VS-171). */
    @Bean
    CachetsEmis cachetsEmis(CachetsOrganisation cachets, ModuleCachetsPkcs11 module, CachetsProprietes p, Clock horloge) {
        return new CachetsEnService(cachets, module, certificats(p.chaineAutorite()), horloge);
    }

    static List<X509Certificate> certificats(String pem) {
        if (pem == null || pem.isBlank()) {
            return List.of();
        }
        try {
            return CertificateFactory.getInstance("X.509").generateCertificates(new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII)))
                    .stream().map(X509Certificate.class::cast).toList();
        } catch (CertificateException e) {
            throw new IllegalStateException("Chaîne de l'autorité des cachets illisible (vinasign.confiance.cachets.chaine-autorite).", e);
        }
    }

    @Bean
    SuiviPlanifie suiviCachetsPlanifie(SuivreCachetsOrganisation suivi) {
        return new SuiviPlanifie(suivi);
    }

    /** Passage périodique ; une seconde réplique est écartée cachet par cachet à l'enregistrement de chaque étape. */
    public static class SuiviPlanifie {

        private final SuivreCachetsOrganisation suivi;

        SuiviPlanifie(SuivreCachetsOrganisation suivi) {
            this.suivi = suivi;
        }

        @Scheduled(fixedDelayString = "${vinasign.confiance.cachets.intervalle:PT5M}", initialDelayString = "${vinasign.confiance.cachets.intervalle:PT5M}")
        public void suivre() {
            suivi.executer();
        }
    }
}
