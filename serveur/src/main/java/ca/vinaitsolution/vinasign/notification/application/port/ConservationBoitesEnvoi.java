package ca.vinaitsolution.vinasign.notification.application.port;

import java.time.Instant;

/** Courriels et SMS envoyés ou abandonnés, toutes organisations : leur destinataire ne survit pas à sa durée de conservation. */
public interface ConservationBoitesEnvoi {

    /** Rend le nombre de messages retirés des boîtes d'envoi. */
    int purger(Instant maintenant);
}
