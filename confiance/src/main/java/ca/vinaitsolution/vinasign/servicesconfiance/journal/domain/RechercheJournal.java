package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Recherche dans le journal pour la console (VS-155) : type d'opération, période en jours UTC (le dernier jour inclus),
 * curseur de rang exclusif, nombre d'entrées par page. Les entrées viennent des plus récentes aux plus anciennes.
 *
 * @param avant  rang exclusif : seules les entrées plus anciennes sont rendues (page suivante)
 * @param limite entre 1 et {@value #LIMITE_MAXIMALE}
 */
public record RechercheJournal(Optional<CodeOperation> operation, Periode periode, OptionalLong avant, int limite) {

    public static final int LIMITE_PAR_DEFAUT = 50;
    public static final int LIMITE_MAXIMALE = 200;

    public RechercheJournal {
        Objects.requireNonNull(operation, "opération");
        Objects.requireNonNull(periode, "période");
        Objects.requireNonNull(avant, "curseur");
        if (limite < 1 || limite > LIMITE_MAXIMALE) {
            throw new IllegalArgumentException("Limite : entre 1 et " + LIMITE_MAXIMALE + ".");
        }
        if (avant.isPresent() && avant.getAsLong() < 1) {
            throw new IllegalArgumentException("Curseur : rang à partir de 1.");
        }
    }

    /** Jours UTC, bornes incluses ; l'une ou l'autre peut manquer. */
    public record Periode(Optional<LocalDate> du, Optional<LocalDate> au) {

        public static final Periode TOUTE = new Periode(Optional.empty(), Optional.empty());

        public Periode {
            Objects.requireNonNull(du, "début");
            Objects.requireNonNull(au, "fin");
            if (du.isPresent() && au.isPresent() && du.get().isAfter(au.get())) {
                throw new IllegalArgumentException("Période : « du » précède ou égale « au ».");
            }
        }

        /** Premier instant compris : minuit UTC du premier jour. */
        public Optional<Instant> debut() {
            return du.map(jour -> jour.atStartOfDay().toInstant(ZoneOffset.UTC));
        }

        /** Premier instant exclu : minuit UTC du lendemain du dernier jour. */
        public Optional<Instant> fin() {
            return au.map(jour -> jour.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));
        }
    }

    /** Page rendue et curseur de la suivante, absent s'il n'y a plus rien. */
    public record Page(List<Entree> entrees, OptionalLong suivant) {
        public Page {
            entrees = List.copyOf(entrees);
            Objects.requireNonNull(suivant, "curseur suivant");
        }
    }

    /**
     * Page tirée des entrées lues : il en faut une de plus que la limite pour savoir s'il reste une page. Le curseur
     * suivant est le rang de la dernière entrée rendue.
     *
     * @param lues entrées des plus récentes aux plus anciennes, au plus {@code limite + 1}
     */
    public Page page(List<Entree> lues) {
        if (lues.size() <= limite) {
            return new Page(lues, OptionalLong.empty());
        }
        List<Entree> rendues = lues.subList(0, limite);
        return new Page(rendues, OptionalLong.of(rendues.get(limite - 1).rang()));
    }
}
