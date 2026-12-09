package ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure;

import java.security.cert.X509Certificate;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.ConsulterCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.application.RepondreOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.PolitiqueOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure.bc.ProtocoleRfc6960;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.infrastructure.bc.Repondeur;

@Configuration
public class StatutConfiguration {

    @Bean
    PolitiqueOcsp politiqueOcsp(StatutProprietes p) {
        return new PolitiqueOcsp(p.validite(), p.interrogationsMaximales());
    }

    @Bean
    ProtocoleRfc6960 protocoleOcsp(StatutProprietes p) {
        return new ProtocoleRfc6960(p.repondeurs().entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> repondeur(p, e.getValue()))));
    }

    static Repondeur repondeur(StatutProprietes p, RepondeurConfigure configure) {
        List<X509Certificate> chaine = ChainePem.lire(configure.chaine());
        if (chaine.size() < 2) {
            throw new IllegalStateException("Chaîne du délégué OCSP : son certificat, puis celui de l'AC.");
        }
        return new Repondeur(chaine.get(1), chaine.get(0),
                ClePkcs11.ouvrir(p.modulePkcs11(), p.pin().toCharArray(), configure.etiquette()));
    }

    @Bean
    RepondreOcsp repondreOcsp(PolitiqueOcsp politique, ProtocoleRfc6960 protocole, ConsulterCertificat registre,
                              Clock horloge) {
        return new RepondreOcsp(politique, protocole, new StatutsParRegistre(registre), horloge);
    }
}
