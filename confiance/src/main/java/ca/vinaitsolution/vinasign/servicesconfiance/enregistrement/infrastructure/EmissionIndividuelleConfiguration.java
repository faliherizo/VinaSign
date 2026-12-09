package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.AutoriteProprietes;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.ProfilConfigure;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.EmettreCertificatIndividuel;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.PolitiqueIndividuelle;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Émission individuelle sur identité vérifiée (VS-173, VS-ADR-012). */
@Configuration
@EnableConfigurationProperties(EmissionIndividuelleProprietes.class)
public class EmissionIndividuelleConfiguration {

    @Bean
    EmettreCertificatIndividuel emettreCertificatIndividuel(EmissionIndividuelleProprietes p, AutoriteProprietes autorite,
                                                            EmettreCertificat emettre, ConsignerOperation consigner, Clock horloge) {
        exigerEphemeres(p.admissibles(), autorite.profils(), p.validiteMaximale());
        return new EmettreCertificatIndividuel(new PolitiqueIndividuelle(p.admissibles(), p.assurances(), p.fraicheur()),
                new PreuveDePossessionPkcs10(), new EmissionParAutorite(emettre),
                new EmettreCertificatIndividuel.Traces(new JournalEmissionIndividuelleConsigne(consigner), horloge));
    }

    /**
     * Un profil ouvert à l'émission individuelle est une entité finale de courte durée : sinon le service ne démarre pas,
     * pour qu'un profil long ne devienne jamais émissible sans opérateur par une erreur de configuration.
     */
    static void exigerEphemeres(Map<String, Set<String>> admissibles, Map<String, ProfilConfigure> profils, Duration maximale) {
        admissibles.values().stream().flatMap(Set::stream).distinct().forEach(code -> {
            ProfilConfigure profil = profils.get(code);
            if (profil == null) {
                throw new IllegalStateException("Émission individuelle : profil « " + code + " » inconnu de l'autorité.");
            }
            if (profil.autorite() || profil.validite().compareTo(maximale) > 0) {
                throw new IllegalStateException("Émission individuelle : le profil « " + code
                        + " » doit être une entité finale valide au plus " + maximale + ".");
            }
        });
    }
}
