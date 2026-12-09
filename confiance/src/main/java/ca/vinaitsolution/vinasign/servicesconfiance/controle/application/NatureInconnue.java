package ca.vinaitsolution.vinasign.servicesconfiance.controle.application;

import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.ControleRefuse;

/** Nature absente ou inactive au référentiel, ou sans exécuteur dans ce service. */
public class NatureInconnue extends ControleRefuse {

    public NatureInconnue(String code) {
        super("Nature d'opération inconnue ou inactive : « " + code + " ».");
    }
}
