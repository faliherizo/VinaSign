package ca.vinaitsolution.vinasign.confiance.application.port;

import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;

/** Alertes d'exploitation du cycle de vie des cachets d'organisation (VS-171). */
public interface AlertesCachet {

    /** Une étape a échoué (module, autorité injoignable) ; la tâche réessaiera au prochain passage. */
    void echec(CachetOrganisation cachet, RuntimeException cause);

    /** L'opérateur d'enregistrement a refusé la demande : intervention requise. */
    void refuse(CachetOrganisation cachet);

    /** Le cachet émis approche de son échéance sans successeur émis. */
    void echeance(CachetOrganisation cachet);
}
