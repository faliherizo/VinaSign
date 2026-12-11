package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.OperationControlee;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Double contrôle des opérations sensibles, tenu par les services de confiance (VS-156) : ils vérifient l'habilitation
 * de chaque personne et refusent qu'une même personne propose et décide.
 *
 * @throws ca.vinaitsolution.vinasign.confiance.domain.OperationConfianceRefusee pour chaque refus des services
 */
public interface ControleConfiance {

    OperationControlee proposer(String nature, Map<String, String> parametres, String proposeur);

    /** Opérations de cette nature encore proposées, plus récentes d'abord. */
    List<OperationControlee> enAttente(String nature);

    OperationControlee consulter(UUID id);

    OperationControlee approuver(UUID id, String decideur);

    OperationControlee rejeter(UUID id, String decideur);
}
