package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsulterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.jdbc.JournalOperationsJdbc;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration
public class JournalConfiguration {

    @Bean
    JournalOperations journalOperations(JdbcClient jdbc) {
        return new JournalOperationsJdbc(jdbc);
    }

    @Bean
    ConsignerOperation consignerOperation(JournalOperations journal, Clock horloge) {
        return new ConsignerOperation(journal, horloge);
    }

    @Bean
    ConsulterJournal consulterJournal(JournalOperations journal,
            @Value("${vinasign.confiance.journal.taille-page:1000}") int taillePage) {
        return new ConsulterJournal(journal, taillePage);
    }

    /** Chaque démarrage est une opération de confiance : une instance qui tourne sans trace serait invisible à l'audit. */
    @Bean
    DemarrageConsigne demarrageConsigne(ConsignerOperation consigner) {
        return new DemarrageConsigne(consigner);
    }

    public record DemarrageConsigne(ConsignerOperation consigner) {
        @EventListener(ApplicationReadyEvent.class)
        public void auDemarrage() {
            consigner.consigner(new CodeOperation("service-demarre"), new Reference("systeme"),
                    new Reference("service:confiance"), Details.AUCUN);
        }
    }
}
