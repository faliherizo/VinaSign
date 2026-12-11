package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.AlerteHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ConservationReleves;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ReleveurSynchronisation;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ReleveurSynchronisation.ReleveImpossible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SourceDeTemps;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SuiviHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ExigenceSynchronisation;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MesureHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Horloge de la TSA surveillée à UTC (VS-161). Chaque relevé est conservé ; la mesure servie à chaque demande vient du
 * dernier relevé, tant qu'il satisfait l'exigence. Lorsque l'horloge quitte la tolérance de la politique, une alerte est
 * levée une fois, au passage, et non à chaque relevé ; l'instant de ce passage est gardé pour la supervision jusqu'au
 * retour dans la tolérance.
 */
public class HorlogeSurveillee implements SourceDeTemps, SuiviHorloge {

    public record Sources(ReleveurSynchronisation releveur, ConservationReleves conservation, AlerteHorloge alerte) {
    }

    private final Sources sources;
    private final ExigenceSynchronisation exigence;
    private final PolitiqueHorodatage politique;
    private final Clock horloge;
    private final AtomicReference<ReleveSynchronisation> dernier = new AtomicReference<>();
    private final AtomicBoolean enAlerte = new AtomicBoolean();
    private final AtomicReference<Instant> horsToleranceDepuis = new AtomicReference<>();

    public HorlogeSurveillee(Sources sources, ExigenceSynchronisation exigence, PolitiqueHorodatage politique, Clock horloge) {
        this.sources = sources;
        this.exigence = exigence;
        this.politique = politique;
        this.horloge = horloge;
    }

    public void surveiller() {
        try {
            ReleveSynchronisation releve = sources.releveur().relever();
            sources.conservation().conserver(releve);
            dernier.set(releve);
        } catch (ReleveImpossible illisible) {
            // Pas de nouveau relevé : le précédent vieillit, et au-delà de sa fraîcheur l'écart devient inconnu.
        }
        MesureHorloge mesure = mesurer();
        if (politique.horlogeFiable(mesure)) {
            enAlerte.set(false);
            horsToleranceDepuis.set(null);
        } else if (enAlerte.compareAndSet(false, true)) {
            horsToleranceDepuis.set(mesure.instant());
            sources.alerte().horsTolerance(mesure.ecart());
        }
    }

    @Override
    public Optional<ReleveSynchronisation> dernierReleve() {
        return Optional.ofNullable(dernier.get());
    }

    @Override
    public Optional<Instant> horsToleranceDepuis() {
        return Optional.ofNullable(horsToleranceDepuis.get());
    }

    @Override
    public MesureHorloge mesurer() {
        Instant maintenant = horloge.instant();
        return new MesureHorloge(maintenant, Optional.ofNullable(dernier.get()).flatMap(r -> exigence.ecart(r, maintenant)));
    }
}
