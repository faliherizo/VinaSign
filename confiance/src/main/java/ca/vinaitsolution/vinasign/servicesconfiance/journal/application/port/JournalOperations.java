package ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.RechercheJournal;
import java.util.List;
import java.util.Optional;

/**
 * Stockage du journal des opérations de confiance : ajout seulement. Aucune méthode de modification ni de suppression ;
 * le stockage les refuse aussi de lui-même (VS-155).
 */
public interface JournalOperations {

    Optional<Entree> derniere();

    /**
     * @throws RangDejaPris si une autre écriture a pris ce rang entre-temps
     * @throws OperationInconnue si le code d'opération n'est pas au référentiel
     */
    void ajouter(Entree entree);

    /** Entrées de rang ≥ {@code depuis}, dans l'ordre, au plus {@code limite}. */
    List<Entree> lire(long depuis, int limite);

    /** Entrées retenues par la recherche, des plus récentes aux plus anciennes, au plus {@code nombre}. */
    List<Entree> rechercher(RechercheJournal recherche, int nombre);

    final class RangDejaPris extends RuntimeException {
        public RangDejaPris(long rang, Throwable cause) {
            super("Rang " + rang + " du journal déjà pris.", cause);
        }
    }

    final class OperationInconnue extends RuntimeException {
        public OperationInconnue(String code, Throwable cause) {
            super("Opération « " + code + " » absente du référentiel type-operation-confiance.", cause);
        }
    }
}
