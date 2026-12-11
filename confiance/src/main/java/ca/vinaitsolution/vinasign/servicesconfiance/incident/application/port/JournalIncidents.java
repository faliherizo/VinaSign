package ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Incident;

/** Consignation de l'ouverture d'un incident au journal chaîné des opérations (VS-155), sans son constat. */
public interface JournalIncidents {

    void ouvert(Incident incident);
}
