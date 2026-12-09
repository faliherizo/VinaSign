package ca.vinaitsolution.vinasign.signature.domain.validation;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Ce que la lecture du document établit pour une signature, sans aucun accès au réseau : la décision n'en dépend que
 * de ces constats.
 *
 * @param lisible            structure de signature décodable
 * @param empreinteConforme  l'empreinte signée est celle du contenu couvert
 * @param cryptoValide       la valeur de signature se vérifie avec la clé du certificat
 * @param chaineVersAncre    le certificat remonte à une ancre de la liste de confiance (VS-190)
 * @param validite           période de validité du certificat du signataire
 * @param statut             statut de révocation trouvé dans les données de validation du document
 * @param preuveExistence    plus ancienne preuve d'existence de la signature (jeton d'horodatage valide), s'il y en a
 */
public record ConstatsSignature(boolean lisible, boolean empreinteConforme, boolean cryptoValide, boolean chaineVersAncre,
                                Validite validite, Statut statut, Optional<Instant> preuveExistence) {

    public ConstatsSignature {
        Objects.requireNonNull(validite, "validité");
        Objects.requireNonNull(statut, "statut");
        Objects.requireNonNull(preuveExistence, "preuve d'existence");
    }

    /** Période de validité du certificat du signataire. */
    public record Validite(Instant debut, Instant fin) {

        public Validite {
            Objects.requireNonNull(debut, "début");
            Objects.requireNonNull(fin, "fin");
        }
    }

    /**
     * Statut de révocation : inconnu (aucune donnée), bon, ou révoqué à une date.
     *
     * @param connu     des données de révocation de l'émetteur figurent dans le document
     * @param revoqueLe date de révocation, absente si le certificat est bon
     */
    public record Statut(boolean connu, Optional<Instant> revoqueLe) {

        public Statut {
            Objects.requireNonNull(revoqueLe, "date de révocation");
            if (!connu && revoqueLe.isPresent()) {
                throw new IllegalArgumentException("Une révocation ne se constate que sur des données de révocation.");
            }
        }

        public static Statut inconnu() {
            return new Statut(false, Optional.empty());
        }

        public static Statut bon() {
            return new Statut(true, Optional.empty());
        }

        public static Statut revoque(Instant le) {
            return new Statut(true, Optional.of(le));
        }
    }
}
