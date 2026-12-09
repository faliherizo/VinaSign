package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

/** L'AC ou le profil demandé n'est pas ouvert à l'enregistrement (une AC ou une TSA ne se demande jamais ainsi). */
public final class ObjetInadmissible extends EnregistrementRefuse {

    public ObjetInadmissible(String autorite, String profil) {
        super("Profil « " + profil + " » de l'AC « " + autorite + " » non ouvert à l'enregistrement.");
    }
}
