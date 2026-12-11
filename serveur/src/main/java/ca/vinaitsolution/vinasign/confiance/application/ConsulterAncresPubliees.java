package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.confiance.application.port.PublicationAncres;
import ca.vinaitsolution.vinasign.confiance.domain.AncresPubliees;
import java.util.Optional;

/**
 * Page publique des ancres de confiance (VS-175) : ce que les services de confiance publient, pour que quiconque récupère
 * et authentifie la racine VinaSign, les CRL et les politiques. Vide tant qu'aucun service n'est relié.
 */
public class ConsulterAncresPubliees {

    private final PublicationAncres publication;

    public ConsulterAncresPubliees(PublicationAncres publication) {
        this.publication = publication;
    }

    public Optional<AncresPubliees> executer() {
        return publication.lire();
    }
}
