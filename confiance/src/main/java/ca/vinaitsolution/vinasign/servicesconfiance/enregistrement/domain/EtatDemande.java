package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain;

import java.util.Locale;

/** États d'une demande de certificat : invariant de la machine d'états, le libellé affiché vient d'un référentiel. */
public enum EtatDemande {
    EN_ATTENTE,
    APPROUVEE,
    REFUSEE;

    public String code() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
