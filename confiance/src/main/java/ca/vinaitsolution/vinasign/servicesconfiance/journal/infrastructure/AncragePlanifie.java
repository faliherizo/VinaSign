package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.AncrerJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.HorodatageJournal.HorodatageIndisponible;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Ancrage périodique de la tête du journal (VS-155), sur chaque instance : le stockage n'accepte qu'un ancrage par rang.
 * Une TSA qui refuse d'émettre (horloge hors tolérance, déjà consignée par VS-161) laisse la tête non ancrée jusqu'au
 * passage suivant ; l'erreur est journalisée pour la supervision, sans donnée.
 */
public class AncragePlanifie {

    private static final Logger JOURNAL = LoggerFactory.getLogger(AncragePlanifie.class);

    private final AncrerJournal ancrer;

    public AncragePlanifie(AncrerJournal ancrer) {
        this.ancrer = ancrer;
    }

    @Scheduled(fixedDelayString = "${vinasign.confiance.journal.ancrage.periode}",
            initialDelayString = "${vinasign.confiance.journal.ancrage.premier}")
    public void ancrer() {
        try {
            ancrer.ancrer();
        } catch (HorodatageIndisponible indisponible) {
            JOURNAL.error("Journal de confiance non ancré : VinaSign Time n'a pas émis de jeton ; nouvel essai au prochain passage.");
        }
    }
}
