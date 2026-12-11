package ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure.jdbc.ReferentielsControleJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.ConsulterIncidents;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.OuvrirIncident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.PlanCompromission;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure.jdbc.CausesIncidentJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure.jdbc.RegistreIncidentsJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import java.time.Clock;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Incidents de sécurité (VS-206) : rôles autorisés et adresse du plan de compromission tirés de la configuration. */
@Configuration
@EnableConfigurationProperties(IncidentProprietes.class)
public class IncidentConfiguration {

    @Bean
    RegistreIncidentsJdbc registreIncidents(JdbcClient jdbc) {
        return new RegistreIncidentsJdbc(jdbc);
    }

    @Bean
    OuvrirIncident ouvrirIncident(JdbcClient jdbc, RegistreIncidentsJdbc registre, ConsignerOperation consigner, IncidentProprietes p, Clock horloge) {
        return new OuvrirIncident(new OuvrirIncident.Regles(new CausesIncidentJdbc(jdbc), new RolesParHabilitations(new ReferentielsControleJdbc(jdbc)),
                p.roles(), new PlanCompromission(p.planCompromission())),
                new OuvrirIncident.Traces(registre, new JournalIncidentsConsigne(consigner), UUID::randomUUID, horloge));
    }

    @Bean
    ConsulterIncidents consulterIncidents(RegistreIncidentsJdbc registre) {
        return new ConsulterIncidents(registre);
    }
}
