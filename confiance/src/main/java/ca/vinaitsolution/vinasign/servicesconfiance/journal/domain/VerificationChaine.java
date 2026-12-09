package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.util.List;
import java.util.OptionalLong;

/**
 * Vérification d'une suite d'entrées du journal : rangs consécutifs, chaque entrée liée à la précédente et scellée.
 * Un extrait se vérifie aussi : il part de l'empreinte que déclare sa première entrée (l'ancrage de l'extrait se prouve
 * alors par le jeton horodaté de sa tête, VS-160). Une vérification se poursuit page par page.
 *
 * @param integre     vrai si aucune rupture
 * @param entrees     nombre d'entrées examinées
 * @param rupture     premier rang fautif
 * @param tete        empreinte de la dernière entrée intègre (origine si aucune)
 * @param rangSuivant rang attendu de l'entrée suivante
 */
public record VerificationChaine(boolean integre, long entrees, OptionalLong rupture, Empreinte tete, long rangSuivant) {

    /** Journal complet : il commence au rang 1, à l'origine. */
    public static VerificationChaine complet(List<Entree> entrees) {
        return depuis(new VerificationChaine(true, 0, OptionalLong.empty(), Empreinte.ORIGINE, 1), entrees);
    }

    public static VerificationChaine extrait(List<Entree> entrees) {
        if (entrees.isEmpty()) {
            return complet(entrees);
        }
        Entree premiere = entrees.get(0);
        return depuis(new VerificationChaine(true, 0, OptionalLong.empty(), premiere.precedente(), premiere.rang()), entrees);
    }

    /** Suite de la vérification sur la page suivante ; une chaîne déjà rompue le reste. */
    public VerificationChaine poursuivre(List<Entree> suite) {
        return integre ? depuis(this, suite) : this;
    }

    private static VerificationChaine depuis(VerificationChaine etat, List<Entree> suite) {
        Empreinte tete = etat.tete();
        long attendu = etat.rangSuivant();
        long examinees = etat.entrees() + suite.size();
        for (Entree e : suite) {
            if (e.rang() != attendu || !e.precedente().equals(tete) || !e.estScellee()) {
                return new VerificationChaine(false, examinees, OptionalLong.of(attendu), tete, attendu);
            }
            tete = e.empreinte();
            attendu++;
        }
        return new VerificationChaine(true, examinees, OptionalLong.empty(), tete, attendu);
    }
}
