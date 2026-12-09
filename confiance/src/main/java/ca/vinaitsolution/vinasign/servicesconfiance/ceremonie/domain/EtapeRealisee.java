package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain;

import java.time.Instant;
import java.util.Objects;

/**
 * Étape faite : qui l'a exécutée, quel témoin l'atteste, ce qu'elle a produit (empreinte d'un certificat, constat).
 */
public record EtapeRealisee(String etape, String executant, String temoin, String resultat, Instant le) {

    public EtapeRealisee {
        Objects.requireNonNull(le, "instant");
        resultat = Codes.texte(resultat, "Résultat de l'étape " + etape);
    }
}
