package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Cadence des CRL d'une AC (VS-181) : une nouvelle CRL toutes les {@code periode}, valable {@code validite}. La validité
 * dépasse strictement la période : la CRL suivante paraît avant que la précédente n'expire, sans trou. Le numéro suit
 * celui de la dernière CRL, jamais en arrière ; une horloge revenue avant la dernière CRL suspend la publication plutôt
 * que d'émettre une CRL antérieure à sa devancière.
 */
public record PolitiqueCrl(Duration periode, Duration validite) {

    public PolitiqueCrl {
        Objects.requireNonNull(periode, "période");
        Objects.requireNonNull(validite, "validité");
        if (periode.isNegative() || periode.isZero()) {
            throw new IllegalArgumentException("Période des CRL strictement positive.");
        }
        if (validite.compareTo(periode) <= 0) {
            throw new IllegalArgumentException("La validité d'une CRL dépasse sa période de publication.");
        }
    }

    public Optional<CrlPubliee> prochaine(Optional<CrlPubliee> derniere, Instant maintenant) {
        if (derniere.isEmpty()) {
            return Optional.of(new CrlPubliee(1, maintenant, maintenant.plus(validite)));
        }
        CrlPubliee precedente = derniere.get();
        if (maintenant.isBefore(precedente.debut().plus(periode))) {
            return Optional.empty();
        }
        return Optional.of(new CrlPubliee(precedente.numero() + 1, maintenant, maintenant.plus(validite)));
    }

    /**
     * CRL publiée sans attendre la fin de la période, après une révocation (VS-174, procédure d'urgence) : numéro suivant,
     * dès maintenant. Une horloge revenue avant la dernière CRL la suspend, comme une publication périodique.
     */
    public Optional<CrlPubliee> urgente(Optional<CrlPubliee> derniere, Instant maintenant) {
        if (derniere.isEmpty()) {
            return Optional.of(new CrlPubliee(1, maintenant, maintenant.plus(validite)));
        }
        if (maintenant.isBefore(derniere.get().debut())) {
            return Optional.empty();
        }
        return Optional.of(new CrlPubliee(derniere.get().numero() + 1, maintenant, maintenant.plus(validite)));
    }
}
