package ca.vinaitsolution.vinasign.servicesconfiance.referentiel.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.application.ConsulterReferentiel;
import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.infrastructure.jdbc.ReferentielsJdbc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration
public class ReferentielConfiguration {

    @Bean
    ConsulterReferentiel consulterReferentiel(JdbcClient jdbc) {
        return new ConsulterReferentiel(new ReferentielsJdbc(jdbc));
    }
}
