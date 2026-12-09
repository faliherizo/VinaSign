package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Politique de VinaSign Time (VS-160, ETSI EN 319 421) : OID de la politique, condensés acceptés, exactitude déclarée
 * dans chaque jeton et tolérance d'écart d'horloge au-delà de laquelle la TSA refuse d'émettre.
 *
 * <p>La tolérance ne dépasse jamais l'exactitude déclarée : un jeton émis avec 100 ms d'écart ne peut pas annoncer
 * une exactitude de 1 ms. Une horloge non surveillée (écart inconnu) est refusée, sauf en laboratoire où la
 * configuration l'autorise explicitement ; en production, chrony mesure l'écart (VS-161).
 *
 * @param oid                         politique de la TSA, sous l'arc d'entreprise IANA de Vina
 * @param algorithmesAcceptes         sous-ensemble non vide de SHA-2
 * @param exactitude                  exactitude déclarée (champ accuracy)
 * @param tolerance                   écart maximal à UTC pour émettre
 * @param horlogeNonSurveilleeToleree vrai en laboratoire seulement
 */
public record PolitiqueHorodatage(String oid, Set<String> algorithmesAcceptes, Duration exactitude, Duration tolerance,
                                  boolean horlogeNonSurveilleeToleree) {

    private static final Pattern OID = Pattern.compile("[0-2](\\.(0|[1-9][0-9]*))+");

    public PolitiqueHorodatage {
        Objects.requireNonNull(oid, "OID de politique");
        Objects.requireNonNull(exactitude, "exactitude");
        Objects.requireNonNull(tolerance, "tolérance");
        if (!OID.matcher(oid).matches()) {
            throw new IllegalArgumentException("OID de politique invalide.");
        }
        algorithmesAcceptes = Set.copyOf(algorithmesAcceptes);
        if (algorithmesAcceptes.isEmpty() || !algorithmesAcceptes.stream().allMatch(a -> AlgorithmeCondensat.sha2(a).isPresent())) {
            throw new IllegalArgumentException("Condensés acceptés : un ou plusieurs SHA-2, rien d'autre.");
        }
        if (exactitude.isNegative() || exactitude.isZero() || tolerance.isNegative() || tolerance.isZero()) {
            throw new IllegalArgumentException("Exactitude et tolérance strictement positives.");
        }
        if (tolerance.compareTo(exactitude) > 0) {
            throw new IllegalArgumentException("La tolérance d'écart ne peut dépasser l'exactitude déclarée dans les jetons.");
        }
    }

    public Decision decider(DemandeHorodatage demande, MesureHorloge horloge) {
        var algorithme = AlgorithmeCondensat.sha2(demande.algorithmeOid())
                .filter(a -> algorithmesAcceptes.contains(a.oid()));
        if (algorithme.isEmpty()) {
            return new Decision.Refuser(MotifRefus.ALGORITHME_REFUSE);
        }
        if (algorithme.get().longueur() != demande.empreinte().length) {
            return new Decision.Refuser(MotifRefus.DEMANDE_MALFORMEE);
        }
        if (demande.politiqueDemandee().filter(p -> !p.equals(oid)).isPresent()) {
            return new Decision.Refuser(MotifRefus.POLITIQUE_NON_ACCEPTEE);
        }
        if (demande.avecExtensions()) {
            return new Decision.Refuser(MotifRefus.EXTENSION_NON_ACCEPTEE);
        }
        return horlogeFiable(horloge) ? new Decision.Emettre(horloge.instant()) : new Decision.Refuser(MotifRefus.TEMPS_INDISPONIBLE);
    }

    /** Vrai si cette mesure permet d'émettre : écart connu dans la tolérance, ou non mesuré en laboratoire seulement. */
    public boolean horlogeFiable(MesureHorloge horloge) {
        return horloge.ecart().map(e -> e.abs().compareTo(tolerance) <= 0).orElse(horlogeNonSurveilleeToleree);
    }
}
