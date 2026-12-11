package ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.EtatOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Opérations sensibles proposées et décidées. */
public interface OperationsSensibles {

    void enregistrer(OperationSensible operation);

    Optional<OperationSensible> trouver(UUID id);

    /** Opérations de cet état et de cette nature (tous si absents), plus récentes d'abord, au plus {@code limite}. */
    List<OperationSensible> lister(Optional<EtatOperation> etat, Optional<String> nature, int limite);

    /**
     * Enregistre la décision d'une opération encore proposée ; de deux décisions concurrentes, une seule passe.
     *
     * @throws ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.ControleRefuse.DejaDecidee si une autre l'a devancée
     */
    void decider(OperationSensible decidee);

    /** Rend à l'état proposé une opération dont l'exécution a échoué après sa décision. */
    void annuler(OperationSensible decidee);
}
