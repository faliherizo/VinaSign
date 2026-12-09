package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.HorlogeSurveillee;
import org.springframework.scheduling.annotation.Scheduled;

/** Relève l'horloge dès le démarrage, puis à l'intervalle configuré. */
public class SurveillanceHorlogePlanifiee {

    private final HorlogeSurveillee horloge;

    public SurveillanceHorlogePlanifiee(HorlogeSurveillee horloge) {
        this.horloge = horloge;
    }

    @Scheduled(fixedDelayString = "${vinasign.confiance.horodatage.horloge.releve}")
    public void relever() {
        horloge.surveiller();
    }
}
