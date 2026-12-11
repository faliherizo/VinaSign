package ca.vinaitsolution.vinasign.etat.infrastructure;

import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.etat.application.ConsulterEtat;
import ca.vinaitsolution.vinasign.etat.application.GererIncidents;
import ca.vinaitsolution.vinasign.etat.application.MesurerObjectifs;
import ca.vinaitsolution.vinasign.etat.application.port.Incidents;
import ca.vinaitsolution.vinasign.etat.application.port.MesureDisponibilite;
import ca.vinaitsolution.vinasign.etat.infrastructure.mesure.MesureParIncidents;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.application.port.Referentiels;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EtatConfiguration {

    @Bean
    GererIncidents gererIncidents(Incidents incidents, ExigerValeurReferentiel referentiel, GenerateurIdentifiant identifiants, Clock horloge) {
        return new GererIncidents(incidents, referentiel, identifiants, horloge);
    }

    @Bean
    MesurerObjectifs mesurerObjectifs(Referentiels referentiels, MesureDisponibilite mesure) {
        return new MesurerObjectifs(referentiels, mesure);
    }

    @Bean
    ConsulterEtat consulterEtat(Incidents incidents, Referentiels referentiels, MesurerObjectifs objectifs, Clock horloge,
                                @Value("${vinasign.etat.historique:P90D}") Duration historique) {
        return new ConsulterEtat(incidents, referentiels, objectifs, horloge, historique);
    }

    /**
     * Méthode de mesure par défaut : les incidents publiés. Une autre méthode (sondes synthétiques) se retient par
     * {@code vinasign.etat.mesure.methode} ; sans adaptateur pour la méthode configurée, le démarrage échoue plutôt que de
     * publier une mesure d'une autre origine que celle annoncée.
     */
    @Bean
    @ConditionalOnProperty(name = "vinasign.etat.mesure.methode", havingValue = MesureParIncidents.METHODE, matchIfMissing = true)
    MesureDisponibilite mesureParIncidents(Incidents incidents, Referentiels referentiels,
                                           @Value("${vinasign.etat.mesure.debut-observation:}") String debutObservation) {
        return new MesureParIncidents(incidents, referentiels, debutObservation.isBlank() ? Instant.EPOCH : Instant.parse(debutObservation));
    }
}
