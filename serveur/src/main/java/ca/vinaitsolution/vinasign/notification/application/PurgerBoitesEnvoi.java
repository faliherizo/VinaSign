package ca.vinaitsolution.vinasign.notification.application;

import ca.vinaitsolution.vinasign.notification.application.port.ConservationBoitesEnvoi;
import java.time.Clock;

/**
 * Retire des boîtes d'envoi les messages envoyés ou abandonnés depuis plus que la durée {@code boite-envoi} du
 * référentiel {@code duree-conservation} (VS-112) : courriel ou numéro ne restent pas au-delà.
 */
public class PurgerBoitesEnvoi {

    private final ConservationBoitesEnvoi boites;
    private final Clock horloge;

    public PurgerBoitesEnvoi(ConservationBoitesEnvoi boites, Clock horloge) {
        this.boites = boites;
        this.horloge = horloge;
    }

    /** Rend le nombre de messages retirés. */
    public int executer() {
        return boites.purger(horloge.instant());
    }
}
