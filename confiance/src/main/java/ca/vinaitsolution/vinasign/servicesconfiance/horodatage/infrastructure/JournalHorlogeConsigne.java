package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.AlerteHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Alerte d'horloge : consignée au journal des opérations (VS-155), preuve pour l'audit de la période sans émission, et
 * journalisée en erreur pour la supervision.
 */
public final class JournalHorlogeConsigne implements AlerteHorloge {

    private static final Logger JOURNAL = LoggerFactory.getLogger(JournalHorlogeConsigne.class);
    private static final CodeOperation HORS_TOLERANCE = new CodeOperation("horloge-hors-tolerance");
    private static final Reference SYSTEME = new Reference("systeme");
    private static final Reference HORLOGE = new Reference("horloge:tsa");

    private final ConsignerOperation consigner;

    public JournalHorlogeConsigne(ConsignerOperation consigner) {
        this.consigner = consigner;
    }

    @Override
    public void horsTolerance(Optional<Duration> ecart) {
        String valeur = ecart.map(Duration::toString).orElse("inconnu");
        consigner.consigner(HORS_TOLERANCE, SYSTEME, HORLOGE, new Details(Map.of("ecart", valeur)));
        JOURNAL.error("Horloge de la TSA hors tolérance (écart {}) : émission suspendue.", valeur);
    }
}
