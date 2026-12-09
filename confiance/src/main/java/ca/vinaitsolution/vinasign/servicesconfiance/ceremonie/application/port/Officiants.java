package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.EtapeScript;

/** Les personnes présentes : qui a exécuté l'étape, quel témoin l'atteste après en avoir vu le résultat. */
public interface Officiants {

    Attestation attester(EtapeScript etape, String resultat);

    /** Une attestation refusée (rôle non tenu, témoin exécutant) est annoncée, puis redemandée. */
    void signaler(String refus);

    record Attestation(String executant, String temoin) {
    }
}
