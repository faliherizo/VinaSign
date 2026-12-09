package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ProcesVerbal;

/** Dépose le procès-verbal clos, signé par la clé de la cérémonie, avec les produits de la cérémonie. */
public interface ArchiveCeremonie {
    void deposer(ProcesVerbal pv);
}
