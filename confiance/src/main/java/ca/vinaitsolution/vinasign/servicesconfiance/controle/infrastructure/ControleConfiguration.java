package ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.ControlerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port.ExecuteurOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure.jdbc.OperationsSensiblesJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure.jdbc.ReferentielsControleJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Double contrôle (VS-156) : les exécuteurs viennent des contextes qui portent l'effet de chaque nature. */
@Configuration
public class ControleConfiguration {

    @Bean
    ControlerOperation controlerOperation(JdbcClient jdbc, List<ExecuteurOperation> executeurs, ConsignerOperation consigner, Clock horloge) {
        ReferentielsControleJdbc referentiels = new ReferentielsControleJdbc(jdbc);
        return new ControlerOperation(new OperationsSensiblesJdbc(jdbc), new ControlerOperation.Regles(referentiels, referentiels), executeurs,
                new ControlerOperation.Traces(new JournalControleConsigne(consigner), UUID::randomUUID, horloge));
    }
}
