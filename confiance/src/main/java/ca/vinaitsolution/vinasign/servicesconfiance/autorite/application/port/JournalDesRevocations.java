package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ChangementStatut;
import java.math.BigInteger;

/** Traces des changements de statut au journal des opérations (VS-155), avec l'opération qui les a décidés. */
public interface JournalDesRevocations {

    /** @param operation référence de l'opération sensible approuvée ({@code operation:<id>}) */
    void statutChange(String autorite, BigInteger numero, ChangementStatut changement, String operation);

    /** La CRL d'urgence n'a pas pu être publiée ; la publication périodique portera le changement. */
    void crlUrgenteDifferee(String autorite, String cause);
}
