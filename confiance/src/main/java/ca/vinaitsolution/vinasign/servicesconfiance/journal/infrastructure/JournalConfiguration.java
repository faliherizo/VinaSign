package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.application.port.NumerosDeSerie;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.Horodater;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.HorodatageProprietes;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.AncrerJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsulterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ExporterJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.VerifierExport;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.HorodatageJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.bc.HorodatageParVinaSignTime;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.bc.VerificationJetonBc;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.jdbc.AncragesJournalJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.jdbc.JournalOperationsJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure.web.JournalControleur;
import java.security.cert.CertificateEncodingException;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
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
    ConsulterJournal consulterJournal(JournalOperations journal, JournalProprietes p) {
        return new ConsulterJournal(journal, p.taillePage());
    }

    @Bean
    AncragesJournal ancragesJournal(JdbcClient jdbc) {
        return new AncragesJournalJdbc(jdbc);
    }

    /** Certificats des unités d'horodatage configurées et de leurs AC, sans doublon, dans l'ordre des chaînes. */
    static List<List<X509Certificate>> chaines(HorodatageProprietes p) {
        return p.unites().values().stream().map(u -> ChainePem.lire(u.chaine())).toList();
    }

    /** VinaSign Time appelé dans le processus, par le protocole RFC 3161 : mêmes règles qu'un client externe. */
    @Bean
    HorodatageJournal horodatageJournal(Horodater horodater, NumerosDeSerie numeros, HorodatageProprietes p)
            throws CertificateEncodingException {
        Set<X509Certificate> certificats = new LinkedHashSet<>();
        chaines(p).forEach(certificats::addAll);
        return new HorodatageParVinaSignTime(horodater::repondre, numeros::suivant, List.copyOf(certificats));
    }

    /** Ancres : la dernière AC de chaque chaîne d'unité configurée, c'est-à-dire la hiérarchie Vina qui l'a émise. */
    @Bean
    VerifierExport verifierExport(HorodatageProprietes p) {
        return new VerifierExport(new VerificationJetonBc(chaines(p).stream().map(c -> c.get(c.size() - 1)).distinct().toList()));
    }

    @Bean
    AncrerJournal ancrerJournal(JournalOperations journal, AncragesJournal ancrages, HorodatageJournal tsa, ConsignerOperation consigner) {
        return new AncrerJournal(journal, ancrages, tsa, consigner);
    }

    @Bean
    ExporterJournal exporterJournal(ConsulterJournal consulter, AncragesJournal ancrages, HorodatageJournal tsa) {
        return new ExporterJournal(consulter, ancrages, tsa);
    }

    @Bean
    JournalControleur.Usages usagesJournal(ConsulterJournal consulter, ExporterJournal exporter, VerifierExport verifier,
                                           AncrerJournal ancrer) {
        return new JournalControleur.Usages(consulter, exporter, verifier, ancrer);
    }

    @Bean
    AncragePlanifie ancragePlanifie(AncrerJournal ancrer) {
        return new AncragePlanifie(ancrer);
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
