package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Contrôle d'un ancrage annoncé par un export : son rang et sa tête, puis son jeton. */
public record ControleAncrage(long rang, ControleJeton controle) {

    public ControleAncrage {
        Objects.requireNonNull(controle, "contrôle");
    }

    /**
     * Ce que l'export lui-même dément, avant toute cryptographie : un rang hors de l'extrait, ou une tête annoncée qui
     * n'est pas l'empreinte de l'entrée à ce rang.
     */
    public static Optional<MotifJeton> position(AncrageRecu ancrage, List<Entree> entrees) {
        Optional<Entree> entree = entrees.stream().filter(e -> e.rang() == ancrage.rang()).findFirst();
        if (entree.isEmpty()) {
            return Optional.of(MotifJeton.RANG_HORS_EXTRAIT);
        }
        return entree.get().empreinte().equals(ancrage.tete()) ? Optional.empty() : Optional.of(MotifJeton.EMPREINTE_DIFFERENTE);
    }
}
