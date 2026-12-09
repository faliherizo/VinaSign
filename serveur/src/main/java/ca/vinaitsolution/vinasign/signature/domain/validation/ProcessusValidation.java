package ca.vinaitsolution.vinasign.signature.domain.validation;

import java.time.Instant;
import java.util.Optional;

/**
 * Processus de validation d'une signature, d'après ETSI EN 319 102-1 : validation de base (§ 5.3 : format, intégrité,
 * cryptographie, chaîne), puis validation avec preuve d'existence (§ 5.5 et § 5.6) qui sauve une signature dont le
 * certificat a expiré ou été révoqué <em>après</em> la preuve. L'heure de validation est fournie par l'appelant.
 */
public final class ProcessusValidation {

    private ProcessusValidation() {
    }

    public static ResultatValidation valider(ConstatsSignature c, Instant maintenant) {
        Optional<SousIndication> base = validationDeBase(c);
        if (base.isPresent()) {
            return ResultatValidation.echec(base.get());
        }
        Instant reference = c.preuveExistence().orElse(maintenant);
        return revocation(c, reference).or(() -> periode(c, reference))
                .map(ResultatValidation::echec).orElseGet(ResultatValidation::reussie);
    }

    private static Optional<SousIndication> validationDeBase(ConstatsSignature c) {
        if (!c.lisible()) {
            return Optional.of(SousIndication.FORMAT_FAILURE);
        }
        if (!c.empreinteConforme()) {
            return Optional.of(SousIndication.HASH_FAILURE);
        }
        if (!c.cryptoValide()) {
            return Optional.of(SousIndication.SIG_CRYPTO_FAILURE);
        }
        return c.chaineVersAncre() ? Optional.empty() : Optional.of(SousIndication.NO_CERTIFICATE_CHAIN_FOUND);
    }

    /**
     * Révoqué au plus tard à la référence (la preuve d'existence, sinon maintenant) : aucune preuve n'établit que la
     * signature précède la révocation, d'où INDETERMINATE / REVOKED_NO_POE (§ 5.5.4), y compris avec une preuve
     * postérieure ; l'oracle EU DSS rend la même décision. Sans donnée de révocation, la décision est reportée (TRY_LATER).
     */
    private static Optional<SousIndication> revocation(ConstatsSignature c, Instant reference) {
        if (!c.statut().connu()) {
            return Optional.of(SousIndication.TRY_LATER);
        }
        return c.statut().revoqueLe().filter(le -> !reference.isBefore(le)).map(le -> SousIndication.REVOKED_NO_POE);
    }

    private static Optional<SousIndication> periode(ConstatsSignature c, Instant reference) {
        if (reference.isBefore(c.validite().debut())) {
            return Optional.of(SousIndication.NOT_YET_VALID);
        }
        return reference.isAfter(c.validite().fin()) ? Optional.of(SousIndication.OUT_OF_BOUNDS_NO_POE) : Optional.empty();
    }
}
