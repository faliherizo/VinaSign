package ca.vinaitsolution.vinasign.chiffrement.infrastructure;

import ca.vinaitsolution.vinasign.chiffrement.application.ChiffrerObjets;
import ca.vinaitsolution.vinasign.chiffrement.application.CoffresDeCles;
import ca.vinaitsolution.vinasign.chiffrement.application.ConfigurerCleOrganisation;
import ca.vinaitsolution.vinasign.chiffrement.application.port.AleatoireCryptographique;
import ca.vinaitsolution.vinasign.chiffrement.application.port.ClesDeDonnees;
import ca.vinaitsolution.vinasign.chiffrement.application.port.CoffreDeCles;
import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.commun.application.port.JournalAudit;
import ca.vinaitsolution.vinasign.commun.application.port.OrganisationCourante;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/**
 * Clés de données des organisations (VS-133, VS-ADR-014). Le coffre de la plateforme est toujours offert ; celui d'Azure
 * Key Vault l'est quand {@code vinasign.chiffrement.azure.actif} le retient. Aucune organisation n'est chiffrée tant
 * qu'elle n'a pas retenu de clé.
 */
@Configuration
@EnableConfigurationProperties(ChiffrementConfiguration.ChiffrementProprietes.class)
public class ChiffrementConfiguration {

    /**
     * @param dureeCache délai maximal entre la révocation chez l'organisation et le refus de lire (clé déballée gardée en mémoire)
     * @param plateforme clés AES-256 de la plateforme, par nom (base64), par l'environnement ou Key Vault
     * @param azure      coffre Azure Key Vault des organisations
     */
    @ConfigurationProperties("vinasign.chiffrement")
    public record ChiffrementProprietes(Duration dureeCache, Plateforme plateforme, Azure azure) {

        public ChiffrementProprietes {
            dureeCache = dureeCache == null ? Duration.ofMinutes(5) : dureeCache;
            plateforme = plateforme == null ? new Plateforme(Map.of()) : plateforme;
            azure = azure == null ? new Azure(false, null, false) : azure;
        }

        public record Plateforme(Map<String, String> cles) {
            public Plateforme {
                cles = cles == null ? Map.of() : Map.copyOf(cles);
            }

            /** Jamais les clés dans une trace. */
            @Override
            public String toString() {
                return "Plateforme[cles=" + cles.keySet() + "]";
            }
        }

        /** @param httpLocal admet {@code http://127.0.0.1} : essais seulement */
        public record Azure(boolean actif, List<String> suffixes, boolean httpLocal) {
            public Azure {
                suffixes = suffixes == null || suffixes.isEmpty() ? List.of(".vault.azure.net", ".managedhsm.azure.net") : List.copyOf(suffixes);
            }
        }
    }

    @Bean
    CoffrePlateforme coffrePlateforme(ChiffrementProprietes p) {
        return new CoffrePlateforme(p.plateforme().cles());
    }

    @Bean
    JetonCoffre jetonCoffre() {
        return ca.vinaitsolution.vinasign.commun.infrastructure.IdentiteAzure::jetonCoffre;
    }

    @Bean
    @ConditionalOnProperty(name = "vinasign.chiffrement.azure.actif", havingValue = "true")
    CoffreAzureKeyVault coffreAzureKeyVault(ChiffrementProprietes p, RestClient.Builder client, JetonCoffre jeton) {
        return new CoffreAzureKeyVault(client.build(), jeton::jeton, p.azure().suffixes(), p.azure().httpLocal());
    }

    @Bean
    CoffresDeCles coffresDeCles(List<CoffreDeCles> coffres) {
        return new CoffresDeCles(coffres);
    }

    @Bean
    AleatoireCryptographique aleatoireCryptographique() {
        SecureRandom aleatoire = new SecureRandom();
        return n -> {
            byte[] octets = new byte[n];
            aleatoire.nextBytes(octets);
            return octets;
        };
    }

    @Bean
    ChiffrerObjets chiffrerObjets(OrganisationCourante organisation, ClesDeDonnees cles, CoffresDeCles coffres, AleatoireCryptographique aleatoire,
                                  Clock horloge, ChiffrementProprietes p) {
        return new ChiffrerObjets(new ChiffrerObjets.Sources(organisation, cles, coffres, aleatoire), horloge, p.dureeCache());
    }

    @Bean
    ConfigurerCleOrganisation configurerCleOrganisation(ClesDeDonnees cles, CoffresDeCles coffres, AleatoireCryptographique aleatoire,
                                                        ChiffrerObjets chiffrement, OrganisationCourante organisation, ActeurCourant acteur,
                                                        JournalAudit audit, GenerateurIdentifiant identifiants, Clock horloge) {
        return new ConfigurerCleOrganisation(cles, coffres, aleatoire, chiffrement,
                new ConfigurerCleOrganisation.Contexte(organisation, acteur, audit, identifiants, horloge));
    }
}
