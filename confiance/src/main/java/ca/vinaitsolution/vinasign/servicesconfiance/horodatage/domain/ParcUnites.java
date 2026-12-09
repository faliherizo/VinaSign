package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.time.Instant;

/**
 * Unités d'horodatage de la TSA et leur période d'usage (VS-162). Le renouvellement de clé se fait sans interruption en
 * déclarant la nouvelle unité avant la fin d'usage de l'ancienne : pendant le chevauchement, la plus récente signe.
 */
public record ParcUnites(List<PeriodeUsageCle> periodes) {

    public ParcUnites {
        periodes = List.copyOf(periodes);
        if (periodes.isEmpty()) {
            throw new IllegalArgumentException("Au moins une unité d'horodatage.");
        }
        if (new HashSet<>(periodes.stream().map(PeriodeUsageCle::unite).toList()).size() != periodes.size()) {
            throw new IllegalArgumentException("Deux unités d'horodatage portent le même code.");
        }
    }

    /** Unité qui signe à cet instant : la plus récente dont la période d'usage le couvre ; aucune hors de toute période. */
    public Optional<PeriodeUsageCle> active(Instant instant) {
        return periodes.stream().filter(p -> p.couvre(instant)).max(Comparator.comparing(PeriodeUsageCle::debut));
    }
}
