package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.NumerosDeSerieAleatoires;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.Horodater;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.MesureLatences;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.SuperviserHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ObservationSources;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SuiviHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.FenetreLatences;
import java.util.List;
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
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(LatencesProprietes.class)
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
    HorlogeNonSurveillee horlogeNonSurveillee(Clock horloge) {
        return new HorlogeNonSurveillee(horloge);
    }

    /** Sans chrony, aucune source à détailler. */
    @Bean
    @ConditionalOnExpression(NON_SURVEILLEE)
    ObservationSources aucuneSource() {
        return List::of;
    }

    @Bean
    @ConditionalOnExpression(SURVEILLEE)
    ReleveurChronyc releveurChronyc(HorlogeProprietes h, Clock horloge) {
        return new ReleveurChronyc(Path.of(h.chronyc()), h.delaiCommande(), horloge);
    }

    @Bean
    @ConditionalOnExpression(SURVEILLEE)
    HorlogeSurveillee horlogeSurveillee(HorlogeProprietes h, ReleveurChronyc releveur, PolitiqueHorodatage politique,
                                        ConsignerOperation consigner, JdbcClient jdbc, Clock horloge) {
        var sources = new HorlogeSurveillee.Sources(releveur, new ConservationRelevesJdbc(jdbc), new JournalHorlogeConsigne(consigner));
        return new HorlogeSurveillee(sources, new ExigenceSynchronisation(h.sourcesMinimales(), h.fraicheur()), politique, horloge);
    }

    @Bean
    MesureLatences mesureLatences(LatencesProprietes p, Clock horloge) {
        return new MesureLatences(new FenetreLatences(p.fenetre(), p.capacite()), horloge);
    }

    @Bean
    SuperviserHorodatage superviserHorodatage(SourceDeTemps temps, SuiviHorloge suivi, ObservationSources sources,
                                              MesureLatences latences, PolitiqueHorodatage politique, HorodatageProprietes p,
                                              Clock horloge) {
        return new SuperviserHorodatage(new SuperviserHorodatage.Mesures(temps, suivi, sources, latences), politique,
                new UnitesConfigurees(p), horloge);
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
