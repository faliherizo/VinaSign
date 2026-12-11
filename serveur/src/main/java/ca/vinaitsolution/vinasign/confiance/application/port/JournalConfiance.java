package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.FiltreJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.PageJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.VerdictExportJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.VerificationJournal;

/** Journal chaîné des opérations de confiance (VS-155), en lecture seule. */
public interface JournalConfiance {

    PageJournal entrees(FiltreJournal filtre);

    VerificationJournal verification();

    /**
     * Export signé tel que les services le produisent (entrées chaînées, jetons d'ancrage, chaîne de la TSA, sceau
     * VinaSign Time) : vérifiable hors ligne.
     */
    byte[] exporter(long depuis, int limite);

    /** Verdict des services sur un export déposé, transmis tel quel ; ils le relisent sans rien en croire. */
    VerdictExportJournal verifierExport(byte[] export);
}
