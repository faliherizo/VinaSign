package ca.vinaitsolution.vinasign.servicesconfiance.journal.application;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.AncragesJournal.AncrageDejaFait;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.HorodatageJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Ancrage;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.time.Instant;
import java.util.Optional;

/**
 * Ancre la tête du journal par un jeton VinaSign Time (VS-155), sans doublon : rien si la tête n'a pas bougé depuis le
 * dernier ancrage. Le jeton est conservé, puis l'ancrage consigné au journal. Deux instances qui ancrent la même tête :
 * le stockage en refuse une, qui s'arrête sans consigner.
 */
public class AncrerJournal {

    static final Reference SYSTEME = new Reference("systeme");
    static final Reference JOURNAL = new Reference("journal:confiance");

    private final JournalOperations journal;
    private final AncragesJournal ancrages;
    private final HorodatageJournal tsa;
    private final ConsignerOperation consigner;

    public AncrerJournal(JournalOperations journal, AncragesJournal ancrages, HorodatageJournal tsa, ConsignerOperation consigner) {
        this.journal = journal;
        this.ancrages = ancrages;
        this.tsa = tsa;
        this.consigner = consigner;
    }

    /** @return l'ancrage fait, absent si la tête n'avait pas bougé ou si une autre instance l'a ancrée */
    public Optional<Ancrage> ancrer() {
        Optional<Entree> tete = journal.derniere();
        if (!Ancrage.necessaire(tete, ancrages.dernier())) {
            return Optional.empty();
        }
        Entree t = tete.orElseThrow();
        Ancrage ancrage = new Ancrage(t.rang(), t.empreinte(), tsa.horodater(t.empreinte()));
        try {
            ancrages.ajouter(ancrage);
        } catch (AncrageDejaFait autreInstance) {
            return Optional.empty();
        }
        consigner.consigner(Ancrage.OPERATION, SYSTEME, JOURNAL, ancrage.details());
        return Optional.of(ancrage);
    }

    public Optional<Instant> dernierAncrage() {
        return ancrages.dernier().map(a -> a.jeton().instant());
    }
}
