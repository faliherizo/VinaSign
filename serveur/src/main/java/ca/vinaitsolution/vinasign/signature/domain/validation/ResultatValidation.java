package ca.vinaitsolution.vinasign.signature.domain.validation;

import java.util.Objects;
import java.util.Optional;

/** Indication et, sauf réussite, sa sous-indication (ETSI EN 319 102-1 § 5.1.3). */
public record ResultatValidation(Indication indication, Optional<SousIndication> sousIndication) {

    public ResultatValidation {
        Objects.requireNonNull(indication, "indication");
        Objects.requireNonNull(sousIndication, "sous-indication");
        if (sousIndication.map(s -> s.indication() != indication).orElse(indication != Indication.TOTAL_PASSED)) {
            throw new IllegalArgumentException("Sous-indication incompatible avec l'indication.");
        }
    }

    public static ResultatValidation reussie() {
        return new ResultatValidation(Indication.TOTAL_PASSED, Optional.empty());
    }

    public static ResultatValidation echec(SousIndication s) {
        return new ResultatValidation(s.indication(), Optional.of(s));
    }
}
