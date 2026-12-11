package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import java.util.Objects;
import java.util.Optional;

/**
 * Demande de cachet telle que l'opérateur d'enregistrement la décide (maquette 02, VS-171, VS-172) : le cachet déposé,
 * l'AC et le profil demandés, le nom du demandeur quand la plateforme le connaît, et si la personne connectée peut
 * décider. La règle « qui demande n'approuve pas » est calculée ici, avant le clic ; l'autorité d'enregistrement la
 * vérifie encore à la décision.
 *
 * @param demandeurNom nom affiché du demandeur, ou {@code null} s'il est inconnu de l'annuaire
 * @param demandeeParMoi la personne connectée est celle qui a demandé ce cachet
 */
public record DossierCachet(CachetOrganisation cachet, Emission emission, String demandeurNom, boolean demandeeParMoi) {

    /** Raison stable pour laquelle la personne connectée ne peut pas décider : elle a demandé le cachet. */
    public static final String MEME_PERSONNE = "meme-personne";

    /** AC émettrice et profil de certificat des cachets d'organisation, chez l'autorité (configuration). */
    public record Emission(String autorite, String profil) {
        public Emission {
            Objects.requireNonNull(autorite, "autorité");
            Objects.requireNonNull(profil, "profil");
        }
    }

    public DossierCachet {
        Objects.requireNonNull(cachet, "cachet");
        Objects.requireNonNull(emission, "émission");
    }

    public boolean peutDecider() {
        return !demandeeParMoi;
    }

    public Optional<String> raison() {
        return demandeeParMoi ? Optional.of(MEME_PERSONNE) : Optional.empty();
    }

    /** La clé est générée dans le module de la plateforme, non extractible, avant le dépôt de la demande. */
    public boolean cleDansLeModule() {
        return cachet.suivi().demande().isPresent();
    }
}
