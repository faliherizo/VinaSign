package ca.vinaitsolution.vinasign.etat.application.port;

import ca.vinaitsolution.vinasign.etat.domain.Disponibilite;
import ca.vinaitsolution.vinasign.etat.domain.Intervalle;
import java.util.List;
import java.util.Map;

/**
 * Source de la disponibilité mesurée publiée à côté des objectifs (VS-124). L'adaptateur retenu est une configuration
 * ({@code vinasign.etat.mesure.methode}) : par défaut, le calcul à partir des incidents publiés ; des sondes synthétiques
 * pourront s'y substituer sans toucher au cas d'utilisation. Chaque adaptateur publie le code de sa méthode (référentiel
 * {@code methode-mesure}), pour que la page dise d'où vient le chiffre.
 */
public interface MesureDisponibilite {

    /** Code de la méthode de mesure, valeur du référentiel {@code methode-mesure}. */
    String methode();

    /**
     * Disponibilité de chacun des composants demandés sur la période. La période de chaque mesure peut être plus courte
     * que celle demandée quand la source n'a pas de donnée avant une date ; nulle, elle signifie « aucune donnée ».
     */
    Map<String, Disponibilite> mesurer(List<String> composants, Intervalle periode);
}
