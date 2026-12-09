package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Entrée du journal des opérations de confiance (VS-155). L'empreinte couvre le rang, l'instant (à la microseconde,
 * précision de la base), l'opération, l'acteur, l'objet, les détails et l'empreinte de l'entrée précédente : modifier,
 * retirer ou insérer une entrée rompt la chaîne.
 */
public record Entree(long rang, Instant instant, CodeOperation operation, Reference acteur, Reference objet, Details details,
                     Empreinte precedente, Empreinte empreinte) {

    public Entree {
        Objects.requireNonNull(instant, "instant");
        Objects.requireNonNull(operation, "opération");
        Objects.requireNonNull(acteur, "acteur");
        Objects.requireNonNull(objet, "objet");
        Objects.requireNonNull(details, "détails");
        Objects.requireNonNull(precedente, "empreinte précédente");
        Objects.requireNonNull(empreinte, "empreinte");
        if (rang < 1) {
            throw new IllegalArgumentException("Le rang commence à 1.");
        }
        instant = instant.truncatedTo(ChronoUnit.MICROS);
    }

    /** Entrée qui suit {@code precedente} (ou ouvre le journal si elle est nulle), empreinte calculée. */
    public static Entree suivante(Entree precedente, Instant instant, CodeOperation operation, Reference acteur, Reference objet,
                                  Details details) {
        long rang = precedente == null ? 1 : precedente.rang() + 1;
        Empreinte avant = precedente == null ? Empreinte.ORIGINE : precedente.empreinte();
        Instant micro = instant.truncatedTo(ChronoUnit.MICROS);
        return new Entree(rang, micro, operation, acteur, objet, details, avant,
                Empreinte.calculer(canonique(rang, micro, operation, acteur, objet, details, avant)));
    }

    /** Vrai si l'empreinte consignée est bien celle du contenu. */
    public boolean estScellee() {
        return empreinte.equals(Empreinte.calculer(canonique(rang, instant, operation, acteur, objet, details, precedente)));
    }

    static String canonique(long rang, Instant instant, CodeOperation operation, Reference acteur, Reference objet, Details details,
                            Empreinte precedente) {
        long micro = ChronoUnit.MICROS.between(Instant.EPOCH, instant);
        return String.join("|", Long.toString(rang), Long.toString(micro), operation.valeur(), acteur.valeur(), objet.valeur(),
                details.canonique(), precedente.hex());
    }
}
