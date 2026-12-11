package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SuiviHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ReleveSynchronisation;
import java.time.Instant;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SourceDeTemps;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MesureHorloge;
import java.time.Clock;
import java.util.Optional;

/**
 * Horloge de l'hôte sans mesure d'écart : l'écart est inconnu, la politique refuse donc d'émettre sauf en laboratoire.
 * En production, chrony la surveille (VS-161, {@code HorlogeSurveillee}).
 */
public class HorlogeNonSurveillee implements SourceDeTemps, SuiviHorloge {

    private final Clock horloge;

    public HorlogeNonSurveillee(Clock horloge) {
        this.horloge = horloge;
    }

    @Override
    public MesureHorloge mesurer() {
        return new MesureHorloge(horloge.instant(), Optional.empty());
    }

    /** Aucun relevé : l'horloge n'est pas surveillée. */
    @Override
    public Optional<ReleveSynchronisation> dernierReleve() {
        return Optional.empty();
    }

    @Override
    public Optional<Instant> horsToleranceDepuis() {
        return Optional.empty();
    }
}
