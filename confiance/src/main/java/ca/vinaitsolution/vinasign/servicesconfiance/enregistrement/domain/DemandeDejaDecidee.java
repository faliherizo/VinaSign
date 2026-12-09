package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

/** Une demande ne se décide qu'une fois : une seconde décision, même concurrente, est refusée. */
public final class DemandeDejaDecidee extends EnregistrementRefuse {

    public DemandeDejaDecidee() {
        super("Demande déjà décidée.");
    }
}
