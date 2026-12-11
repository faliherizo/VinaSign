package ca.vinaitsolution.vinasign.servicesconfiance.journal.domain;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Sceau d'un export du journal (VS-155) : un jeton VinaSign Time sur l'empreinte SHA-256 de la forme canonique
 * {@link #FORME}. Les entrées étant chaînées, la tête de l'extrait les couvre toutes ; les bornes et les ancrages
 * annoncés y sont liés. Un extrait vide se décrit par les rangs 0 et l'origine.
 */
public final class SceauExport {

    public static final String FORME = "format|premier rang|précédente de la première entrée|dernier rang|tête de l'extrait|"
            + "rang:tête des ancrages, séparés par des virgules";

    private SceauExport() {
    }

    public static String canonique(String format, List<Entree> entrees, List<? extends PointAncre> ancrages) {
        String points = ancrages.stream().map(a -> a.rang() + ":" + a.tete().hex()).collect(Collectors.joining(","));
        if (entrees.isEmpty()) {
            return String.join("|", format, "0", Empreinte.ORIGINE.hex(), "0", Empreinte.ORIGINE.hex(), points);
        }
        Entree premiere = entrees.get(0);
        Entree derniere = entrees.get(entrees.size() - 1);
        return String.join("|", format, Long.toString(premiere.rang()), premiere.precedente().hex(), Long.toString(derniere.rang()),
                derniere.empreinte().hex(), points);
    }

    public static Empreinte empreinte(String format, List<Entree> entrees, List<? extends PointAncre> ancrages) {
        return Empreinte.calculer(canonique(format, entrees, ancrages));
    }
}
