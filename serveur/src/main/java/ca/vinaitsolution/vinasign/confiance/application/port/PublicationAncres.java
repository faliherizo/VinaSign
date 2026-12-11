package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.domain.AncresPubliees;
import java.util.Optional;

/**
 * Ancres publiées par les services de confiance (VS-175), lues sur leur connecteur public. Vide quand la plateforme n'est
 * reliée à aucun service de confiance (démonstration, poste de développement) : les ancres ne sont pas encore publiées.
 */
public interface PublicationAncres {

    /**
     * @throws IllegalStateException si le service de confiance configuré ne répond pas ou répond de façon illisible
     */
    Optional<AncresPubliees> lire();
}
