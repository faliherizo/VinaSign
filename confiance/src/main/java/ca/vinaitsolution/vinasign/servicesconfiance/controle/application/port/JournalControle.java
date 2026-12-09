package ca.vinaitsolution.vinasign.servicesconfiance.controle.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;

/** Traces du double contrôle au journal des opérations (VS-155). */
public interface JournalControle {

    void proposee(OperationSensible operation);

    void decidee(OperationSensible operation);
}
