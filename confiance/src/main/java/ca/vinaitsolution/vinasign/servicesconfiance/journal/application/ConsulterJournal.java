package ca.vinaitsolution.vinasign.servicesconfiance.journal.application;

import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.port.JournalOperations;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Entree;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.RechercheJournal;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.VerificationChaine;
import java.util.List;

/** Lecture vérifiée du journal : un extrait exportable, ou la vérification du journal entier page par page (VS-155). */
public class ConsulterJournal {

    private final JournalOperations journal;
    private final int taillePage;

    public ConsulterJournal(JournalOperations journal, int taillePage) {
        if (taillePage < 1) {
            throw new IllegalArgumentException("Taille de page du journal : au moins 1.");
        }
        this.journal = journal;
        this.taillePage = taillePage;
    }

    public record Extrait(List<Entree> entrees, VerificationChaine verification) {}

    public Extrait extrait(long depuis, int limite) {
        if (depuis < 1 || limite < 1 || limite > taillePage) {
            throw new IllegalArgumentException("Extrait : rang ≥ 1 et limite entre 1 et " + taillePage + ".");
        }
        List<Entree> entrees = journal.lire(depuis, limite);
        return new Extrait(entrees, VerificationChaine.extrait(entrees));
    }

    /** Une page de la recherche, et le curseur de la suivante s'il en reste une. */
    public RechercheJournal.Page rechercher(RechercheJournal recherche) {
        return recherche.page(journal.rechercher(recherche, recherche.limite() + 1));
    }

    public VerificationChaine verifierTout() {
        VerificationChaine verification = VerificationChaine.complet(List.of());
        List<Entree> page = journal.lire(1, taillePage);
        while (!page.isEmpty()) {
            verification = verification.poursuivre(page);
            boolean derniere = page.size() < taillePage || !verification.integre();
            page = derniere ? List.of() : journal.lire(verification.rangSuivant(), taillePage);
        }
        return verification;
    }
}
