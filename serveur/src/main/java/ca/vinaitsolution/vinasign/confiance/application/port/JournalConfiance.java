package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.FiltreJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.PageJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.VerificationJournal;

/** Journal chaîné des opérations de confiance (VS-155), en lecture seule. */
public interface JournalConfiance {

    PageJournal entrees(FiltreJournal filtre);

    VerificationJournal verification();

    /** Export tel que les services le produisent (format, algorithme, forme canonique, entrées) : vérifiable hors ligne. */
    byte[] exporter(long depuis, int limite);
}
