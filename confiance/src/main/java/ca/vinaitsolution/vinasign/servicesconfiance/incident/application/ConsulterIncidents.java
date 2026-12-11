package ca.vinaitsolution.vinasign.servicesconfiance.incident.application;

import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.RegistreIncidents;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Incident;
import java.util.List;

/** Incidents de sécurité encore ouverts, pour la supervision de la console : les plus récents, jamais tout l'historique. */
public class ConsulterIncidents {

    static final int LISTE_MAXIMALE = 50;

    private final RegistreIncidents registre;

    public ConsulterIncidents(RegistreIncidents registre) {
        this.registre = registre;
    }

    public List<Incident> ouverts() {
        return registre.ouverts(LISTE_MAXIMALE);
    }
}
