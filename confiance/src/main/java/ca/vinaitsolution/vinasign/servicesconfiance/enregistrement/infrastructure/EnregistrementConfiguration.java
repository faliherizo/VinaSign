package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure.jdbc.TitulairesDesDemandes;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.ConsulterDemandes;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.DeciderDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.DeposerDemande;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.PolitiqueEnregistrement;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure.jdbc.DemandesCertificatJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure.jdbc.MotifsDeRefusJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration
@EnableConfigurationProperties(EnregistrementProprietes.class)
public class EnregistrementConfiguration {

    @Bean
    DemandesCertificatJdbc demandesCertificat(JdbcClient jdbc) {
        return new DemandesCertificatJdbc(jdbc);
    }

    @Bean
    TitulairesDesDemandes titulaires(JdbcClient jdbc) {
        return new TitulairesDesDemandes(jdbc);
    }

    @Bean
    MotifsDeRefusJdbc motifsDeRefus(JdbcClient jdbc) {
        return new MotifsDeRefusJdbc(jdbc);
    }

    @Bean
    JournalEnregistrementConsigne journalEnregistrement(ConsignerOperation consigner) {
        return new JournalEnregistrementConsigne(consigner);
    }

    @Bean
    DeposerDemande deposerDemande(EnregistrementProprietes p, DemandesCertificatJdbc demandes,
                                  JournalEnregistrementConsigne journal, Clock horloge) {
        return new DeposerDemande(new PolitiqueEnregistrement(p.admissibles()),
                new PreuveDePossessionPkcs10(), new DeposerDemande.Collaborateurs(demandes, journal, new IdentifiantsAleatoires(), horloge));
    }

    @Bean
    DeciderDemande deciderDemande(DemandesCertificatJdbc demandes, EmettreCertificat emettre, MotifsDeRefusJdbc motifs,
                                  JournalEnregistrementConsigne journal, Clock horloge) {
        return new DeciderDemande(demandes, new EmissionParAutorite(emettre), motifs, new DeciderDemande.Traces(journal, horloge));
    }

    @Bean
    ConsulterDemandes consulterDemandes(DemandesCertificatJdbc demandes, MotifsDeRefusJdbc motifs) {
        return new ConsulterDemandes(demandes, motifs);
    }
}
