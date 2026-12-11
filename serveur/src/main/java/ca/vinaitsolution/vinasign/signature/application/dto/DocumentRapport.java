package ca.vinaitsolution.vinasign.signature.application.dto;

import java.util.List;

/**
 * Rapport de vérification rédigé (VS-191), prêt à mettre en page : langue, titre et blocs dans l'ordre de lecture. Tous
 * les textes sont déjà libellés dans la langue demandée.
 *
 * @param langue code ISO 639-1, déclaré comme langue du PDF
 */
public record DocumentRapport(String langue, String titre, List<Bloc> blocs) {

    public DocumentRapport {
        blocs = List.copyOf(blocs);
    }

    /** Élément de contenu, balisé selon sa nature dans le PDF. */
    public sealed interface Bloc permits Intertitre, Paragraphe, Tableau {
    }

    /** @param niveau 2 pour une section, 3 pour une sous-section (le titre du document est le niveau 1) */
    public record Intertitre(int niveau, String texte) implements Bloc {
    }

    /** @param important vrai pour le verdict, mis en évidence autrement que par la couleur */
    public record Paragraphe(String texte, boolean important) implements Bloc {
    }

    /** Tableau à deux colonnes : en-tête de ligne, puis valeur. */
    public record Tableau(List<Ligne> lignes) implements Bloc {

        public Tableau {
            lignes = List.copyOf(lignes);
        }
    }

    public record Ligne(String libelle, String valeur) {
    }
}
