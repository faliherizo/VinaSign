package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port;

import java.time.Duration;
import java.util.Optional;

/** Signale que l'horloge sort de la tolérance de la politique : la TSA cesse d'émettre jusqu'au retour. */
public interface AlerteHorloge {

    /** @param ecart écart mesuré, ou vide s'il n'est plus mesuré */
    void horsTolerance(Optional<Duration> ecart);
}
