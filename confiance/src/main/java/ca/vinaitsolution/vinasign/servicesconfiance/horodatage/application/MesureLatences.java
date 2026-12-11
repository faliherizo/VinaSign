package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.FenetreLatences;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;

/**
 * Mesure la durée de traitement des demandes d'horodatage (VS-164) à l'horloge injectée, et en garde la fenêtre
 * glissante. Une demande qui échoue est mesurée aussi : sa durée compte pour le service rendu.
 */
public class MesureLatences {

    private final FenetreLatences fenetre;
    private final Clock horloge;

    public MesureLatences(FenetreLatences fenetre, Clock horloge) {
        this.fenetre = fenetre;
        this.horloge = horloge;
    }

    public <T> T mesurer(Supplier<T> traitement) {
        Instant debut = horloge.instant();
        try {
            return traitement.get();
        } finally {
            Instant fin = horloge.instant();
            fenetre.enregistrer(fin, Duration.between(debut, fin));
        }
    }

    public FenetreLatences.Resume resume() {
        return fenetre.resume(horloge.instant());
    }

    public Duration fenetre() {
        return fenetre.fenetre();
    }
}
