package ca.vinaitsolution.vinasign.servicesconfiance.controle.domain;

import java.time.Duration;
import java.util.Objects;

/**
 * Nature d'une opération sensible, lue du référentiel : le rôle exigé de qui la propose et de qui l'approuve, le nombre
 * de personnes distinctes requises (une : effet immédiat, ex. suspension d'urgence ; deux : double contrôle) et le délai
 * au-delà duquel une proposition non approuvée expire.
 */
public record NatureOperation(String code, String roleRequis, int personnes, Duration delai) {

    public NatureOperation {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(roleRequis, "rôle requis");
        if (personnes < 1 || personnes > 2) {
            throw new IllegalArgumentException("Une opération sensible requiert une ou deux personnes.");
        }
        if (delai == null || delai.isNegative() || delai.isZero()) {
            throw new IllegalArgumentException("Délai d'approbation invalide.");
        }
    }

    public boolean exigeDoubleControle() {
        return personnes == 2;
    }
}
