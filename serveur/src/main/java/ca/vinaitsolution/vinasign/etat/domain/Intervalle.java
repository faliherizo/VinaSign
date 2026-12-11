package ca.vinaitsolution.vinasign.etat.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Intervalle de temps [début, fin] ; une fin égale au début en fait un intervalle vide. */
public record Intervalle(Instant debut, Instant fin) {

    public Intervalle {
        if (debut == null || fin == null || fin.isBefore(debut)) {
            throw new IllegalArgumentException("Intervalle incomplet ou fin antérieure au début.");
        }
    }

    public Duration duree() {
        return Duration.between(debut, fin);
    }

    /** Part de cet intervalle comprise dans le cadre ; vide quand ils ne se recouvrent pas sur une durée non nulle. */
    public Optional<Intervalle> dans(Intervalle cadre) {
        Instant d = debut.isAfter(cadre.debut) ? debut : cadre.debut;
        Instant f = fin.isBefore(cadre.fin) ? fin : cadre.fin;
        return d.isBefore(f) ? Optional.of(new Intervalle(d, f)) : Optional.empty();
    }

    /**
     * Fusionne les intervalles qui se chevauchent ou se touchent : deux incidents simultanés sur un composant ne comptent
     * qu'une fois la durée commune. Résultat trié par début.
     */
    public static List<Intervalle> fusionner(Collection<Intervalle> intervalles) {
        List<Intervalle> tries = intervalles.stream().sorted(Comparator.comparing(Intervalle::debut)).toList();
        List<Intervalle> fusion = new ArrayList<>();
        for (Intervalle i : tries) {
            int dernier = fusion.size() - 1;
            if (dernier >= 0 && !i.debut.isAfter(fusion.get(dernier).fin)) {
                Intervalle precedent = fusion.get(dernier);
                fusion.set(dernier, new Intervalle(precedent.debut, i.fin.isAfter(precedent.fin) ? i.fin : precedent.fin));
            } else {
                fusion.add(i);
            }
        }
        return List.copyOf(fusion);
    }
}
