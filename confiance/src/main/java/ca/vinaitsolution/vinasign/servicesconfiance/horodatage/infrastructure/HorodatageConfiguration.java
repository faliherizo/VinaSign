package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.NumerosDeSerieAleatoires;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.Horodater;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.application.port.NumerosDeSerie;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SourceDeTemps;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.bc.ProtocoleRfc3161;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.bc.RotationDesUnites;
import java.util.Map;
import java.util.TreeMap;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.HorlogeSurveillee;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ExigenceSynchronisation;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.chrony.ReleveurChronyc;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.jdbc.ConservationRelevesJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.HashSet;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.context.annotation.Configuration;

@Configuration
public class HorodatageConfiguration {

    private static final String CHRONYC = "'${vinasign.confiance.horodatage.horloge.chronyc:}'.isBlank()";
    static final String NON_SURVEILLEE = CHRONYC;
    static final String SURVEILLEE = "!" + CHRONYC;

    @Bean
    PolitiqueHorodatage politiqueHorodatage(HorodatageProprietes p) {
        return new PolitiqueHorodatage(p.politique(), new HashSet<>(p.algorithmes()), p.exactitude(), p.tolerance(),
                p.horlogeNonSurveilleeToleree());
    }

    /** Sans chronyc configuré : laboratoire, écart inconnu (refusé sauf tolérance explicite de la politique). */
    @Bean
    @ConditionalOnExpression(NON_SURVEILLEE)
    SourceDeTemps horlogeNonSurveillee(Clock horloge) {
        return new HorlogeNonSurveillee(horloge);
    }

    @Bean
    @ConditionalOnExpression(SURVEILLEE)
    HorlogeSurveillee horlogeSurveillee(HorlogeProprietes h, PolitiqueHorodatage politique, ConsignerOperation consigner,
                                        JdbcClient jdbc, Clock horloge) {
        var sources = new HorlogeSurveillee.Sources(new ReleveurChronyc(Path.of(h.chronyc()), h.delaiCommande(), horloge),
                new ConservationRelevesJdbc(jdbc), new JournalHorlogeConsigne(consigner));
        return new HorlogeSurveillee(sources, new ExigenceSynchronisation(h.sourcesMinimales(), h.fraicheur()), politique, horloge);
    }

    @Bean
    @ConditionalOnExpression(SURVEILLEE)
    SurveillanceHorlogePlanifiee surveillanceHorloge(HorlogeSurveillee horloge) {
        return new SurveillanceHorlogePlanifiee(horloge);
    }

    @Bean
    ProtocoleHorodatage protocoleHorodatage(HorodatageProprietes p, PolitiqueHorodatage politique) {
        Map<String, ProtocoleRfc3161> unites = new TreeMap<>();
        p.unites().forEach((code, unite) -> unites.put(code, new ProtocoleRfc3161(politique,
                ClePkcs11.ouvrir(p.modulePkcs11(), p.pin().toCharArray(), unite.etiquette()), ChainePem.lire(unite.chaine()))));
        return new RotationDesUnites(unites, p.usageCle());
    }

    @Bean
    NumerosDeSerie numerosDeSerie() {
        return new NumerosDeSerieAleatoires(new SecureRandom());
    }

    @Bean
    Horodater horodater(PolitiqueHorodatage politique, SourceDeTemps temps, ProtocoleHorodatage protocole, NumerosDeSerie numeros) {
        return new Horodater(politique, temps, protocole, numeros);
    }
}
