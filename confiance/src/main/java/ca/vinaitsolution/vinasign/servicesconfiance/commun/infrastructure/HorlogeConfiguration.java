package ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Horloge injectée partout : jamais d'appel direct au temps système dans le code métier. */
@Configuration
public class HorlogeConfiguration {

    @Bean
    Clock horloge() {
        return Clock.systemUTC();
    }
}
