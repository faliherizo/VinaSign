package ca.vinaitsolution.vinasign.etat.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.Collection;
import java.util.Optional;

/**
 * Disponibilité mesurée d'un composant (VS-124) : part de la période observée passée hors indisponibilité. Les
 * indisponibilités sont bornées à la période puis fusionnées, pour qu'une durée ne compte jamais deux fois.
 */
public record Disponibilite(Intervalle periode, Duration indisponible) {

    /**
     * Trois décimales, tronquées et jamais arrondies à la hausse : 99,8999 % s'affiche 99,899 % et ne peut pas passer pour
     * l'atteinte d'une cible de 99,9 %.
     */
    public static final int DECIMALES = 3;

    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    public Disponibilite {
        if (periode == null || indisponible == null || indisponible.isNegative() || indisponible.compareTo(periode.duree()) > 0) {
            throw new IllegalArgumentException("Indisponibilité absente, négative ou plus longue que la période.");
        }
    }

    /** Mesure sur la période à partir d'indisponibilités brutes, qui peuvent déborder la période ou se chevaucher. */
    public static Disponibilite sur(Intervalle periode, Collection<Intervalle> indisponibilites) {
        Duration cumul = Intervalle.fusionner(indisponibilites.stream().flatMap(i -> i.dans(periode).stream()).toList()).stream()
                .map(Intervalle::duree).reduce(Duration.ZERO, Duration::plus);
        return new Disponibilite(periode, cumul);
    }

    /** Pourcentage du temps disponible ; vide quand la période observée est nulle (aucune donnée sur la période). */
    public Optional<BigDecimal> pourcentage() {
        Duration total = periode.duree();
        if (total.isZero()) {
            return Optional.empty();
        }
        return Optional.of(secondes(total.minus(indisponible)).multiply(CENT).divide(secondes(total), DECIMALES, RoundingMode.DOWN));
    }

    /** Durée exacte en secondes, nanosecondes comprises, sans dépassement quelle que soit la longueur de la période. */
    private static BigDecimal secondes(Duration d) {
        return BigDecimal.valueOf(d.getSeconds()).add(BigDecimal.valueOf(d.getNano(), 9));
    }

    /** Vrai quand la mesure publiée atteint la cible ; vide sans donnée sur la période. */
    public Optional<Boolean> atteint(BigDecimal cible) {
        return pourcentage().map(p -> p.compareTo(cible) >= 0);
    }
}
