package ca.vinaitsolution.vinasign.servicesconfiance.referentiel.application;

import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.application.port.Referentiels;
import ca.vinaitsolution.vinasign.servicesconfiance.referentiel.domain.ValeurReferentiel;
import java.util.List;

/** Valeurs actives d'un référentiel, pour la console d'exploitation (listes, pastilles, libellés). */
public class ConsulterReferentiel {

    private final Referentiels referentiels;

    public ConsulterReferentiel(Referentiels referentiels) {
        this.referentiels = referentiels;
    }

    /** @throws ReferentielInconnu si le type n'existe pas */
    public List<ValeurReferentiel> valeurs(String type) {
        return referentiels.actives(type).orElseThrow(ReferentielInconnu::new);
    }
}
