package ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import java.util.Optional;
import java.util.UUID;

/** Opérations sensibles proposées et décidées. */
public interface OperationsSensibles {

    void enregistrer(OperationSensible operation);

    Optional<OperationSensible> trouver(UUID id);

    /**
     * Enregistre la décision d'une opération encore proposée ; de deux décisions concurrentes, une seule passe.
     *
     * @throws ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.ControleRefuse.DejaDecidee si une autre l'a devancée
     */
    void decider(OperationSensible decidee);

    /** Rend à l'état proposé une opération dont l'exécution a échoué après sa décision. */
    void annuler(OperationSensible decidee);
}
