package ca.vinaitsolution.vinasign.servicesconfiance.journal.application;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations.RangDejaPris;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.time.Clock;

/**
 * Consigne une opération de confiance à la suite du journal (VS-155). Deux écritures concurrentes visent le même rang :
 * le stockage en refuse une, qui se rechaîne sur la nouvelle tête. Le nombre d'essais est borné : au-delà, l'opération
 * échoue plutôt que de rester sans trace.
 */
public class ConsignerOperation {

    static final int ESSAIS = 5;

    private final JournalOperations journal;
    private final Clock horloge;

    public ConsignerOperation(JournalOperations journal, Clock horloge) {
        this.journal = journal;
        this.horloge = horloge;
    }

    public Entree consigner(CodeOperation operation, Reference acteur, Reference objet, Details details) {
        RangDejaPris dernierConflit = null;
        for (int essai = 0; essai < ESSAIS; essai++) {
            Entree entree = Entree.suivante(journal.derniere().orElse(null), horloge.instant(), operation, acteur, objet, details);
            try {
                journal.ajouter(entree);
                return entree;
            } catch (RangDejaPris conflit) {
                dernierConflit = conflit;
            }
        }
        throw new IllegalStateException("Journal de confiance saturé : opération non consignée.", dernierConflit);
    }
}
