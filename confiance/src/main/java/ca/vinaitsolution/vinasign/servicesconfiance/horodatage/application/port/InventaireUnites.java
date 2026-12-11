package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PeriodeUsageCle;
import java.util.List;
import java.util.Objects;

/** Unités d'horodatage déclarées sur ce site (VS-162), pour la supervision : jamais une clé ni un PIN. */
public interface InventaireUnites {

    List<Unite> unites();

    /**
     * @param periode        période d'usage de la clé et fin de validité du certificat
     * @param sujet          sujet du certificat de l'unité
     * @param emplacementCle libellé de configuration décrivant où est la clé
     */
    record Unite(PeriodeUsageCle periode, String sujet, String emplacementCle) {
        public Unite {
            Objects.requireNonNull(periode, "période");
            Objects.requireNonNull(sujet, "sujet");
            Objects.requireNonNull(emplacementCle, "emplacement de la clé");
        }
    }
}
