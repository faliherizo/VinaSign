package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Ancrage de la chaîne (VS-155) : l'empreinte de tête au rang donné, attestée par un jeton VinaSign Time dont le
 * {@code messageImprint} est cette empreinte (SHA-256, ses 32 octets). L'ancrage est lui-même consigné au journal sous
 * l'opération {@value #CODE} ; cette entrée seule ne fait pas « bouger » la tête, sinon chaque période ancrerait sa
 * propre consignation.
 */
public record Ancrage(long rang, Empreinte tete, JetonHorodatage jeton) implements PointAncre {

    /** Code de l'opération au référentiel {@code type-operation-confiance} (donnée initiale désignée par son code). */
    public static final String CODE = "journal-ancre";
    public static final CodeOperation OPERATION = new CodeOperation(CODE);
    static final String DETAIL_RANG = "rang";

    public Ancrage {
        Objects.requireNonNull(tete, "tête ancrée");
        Objects.requireNonNull(jeton, "jeton");
        if (rang < 1) {
            throw new IllegalArgumentException("Le rang ancré commence à 1.");
        }
    }

    /** Ancre la tête si elle existe et a bougé depuis le dernier ancrage (sa seule consignation ne compte pas). */
    public static boolean necessaire(Optional<Entree> tete, Optional<Ancrage> dernier) {
        if (tete.isEmpty()) {
            return false;
        }
        if (dernier.isEmpty()) {
            return true;
        }
        Entree t = tete.get();
        long ancre = dernier.get().rang();
        boolean consignation = t.rang() == ancre + 1 && t.operation().equals(OPERATION)
                && Long.toString(ancre).equals(t.details().valeur(DETAIL_RANG));
        return t.rang() != ancre && !consignation;
    }

    /** Détails consignés au journal : rang et tête ancrés, instant du jeton ; le jeton lui-même est conservé à part. */
    public Details details() {
        return new Details(Map.of(DETAIL_RANG, Long.toString(rang), "tete", tete.hex(), "instant", jeton.instant().toString()));
    }
}
