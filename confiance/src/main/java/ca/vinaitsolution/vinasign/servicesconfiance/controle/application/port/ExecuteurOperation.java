package ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import java.util.Map;

/**
 * Exécute une opération sensible approuvée. Chaque nature a son exécuteur, fourni par le contexte qui en porte l'effet
 * (ex. révocation par le contexte autorite) : une nature s'ajoute par un exécuteur de plus, sans toucher au contrôle.
 */
public interface ExecuteurOperation {

    String nature();

    /** Référence de ce sur quoi porte l'opération, déduite de ses paramètres (ex. {@code certificat:signatures.1f}). */
    String objet(Map<String, String> parametres);

    /** Refuse, avant toute proposition, des paramètres inexécutables (certificat inconnu, motif inactif). */
    void verifier(OperationSensible operation);

    void executer(OperationSensible operation);
}
