package ca.vinaitsolution.vinasign.confiance.application;

import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.confiance.application.port.HistoriqueListe;
import ca.vinaitsolution.vinasign.confiance.application.port.LecteurAncre;
import ca.vinaitsolution.vinasign.confiance.domain.AncreDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.EmpreinteAncre;
import ca.vinaitsolution.vinasign.confiance.domain.ListeDeConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationListe;
import ca.vinaitsolution.vinasign.confiance.domain.ModificationRefusee;
import ca.vinaitsolution.vinasign.confiance.domain.OperationListe;
import ca.vinaitsolution.vinasign.referentiel.application.ExigerValeurReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import java.time.Clock;

/**
 * Ajoute ou retire une ancre de la liste de confiance (VS-190) : motif tiré du référentiel {@code motif-liste-confiance}
 * et propre à l'opération, acteur authentifié, version suivante consignée. Deux administrateurs qui modifient la même
 * version : le second est refusé et relit la liste.
 */
public class ModifierListeDeConfiance {

    private static final CodeReferentiel MOTIFS = new CodeReferentiel("motif-liste-confiance");

    private final HistoriqueListe historique;
    private final LecteurAncre lecteur;
    private final ExigerValeurReferentiel referentiel;
    private final Contexte contexte;

    /** Acteur authentifié et horloge. */
    public record Contexte(ActeurCourant acteur, Clock horloge) {
    }

    public ModifierListeDeConfiance(HistoriqueListe historique, LecteurAncre lecteur, ExigerValeurReferentiel referentiel,
                                    Contexte contexte) {
        this.historique = historique;
        this.lecteur = lecteur;
        this.referentiel = referentiel;
        this.contexte = contexte;
    }

    public ModificationListe ajouter(byte[] certificat, String motif) {
        exigerMotif(motif, OperationListe.AJOUT);
        AncreDeConfiance ancre = lecteur.lire(certificat);
        return consigner(ListeDeConfiance.rejouer(historique.toutes()), OperationListe.AJOUT, ancre, motif);
    }

    public ModificationListe retirer(EmpreinteAncre empreinte, String motif) {
        exigerMotif(motif, OperationListe.RETRAIT);
        ListeDeConfiance courante = ListeDeConfiance.rejouer(historique.toutes());
        return consigner(courante, OperationListe.RETRAIT, courante.ancre(empreinte), motif);
    }

    private ModificationListe consigner(ListeDeConfiance courante, OperationListe operation, AncreDeConfiance ancre,
                                       String motif) {
        ModificationListe modification = courante.modifier(operation, ancre, motif, contexte.acteur().courant(),
                contexte.horloge().instant());
        historique.consigner(modification);
        return modification;
    }

    private void exigerMotif(String motif, OperationListe operation) {
        String applicable = referentiel.executer(MOTIFS, new CodeReferentiel(motif)).attributs().get("operation");
        if (!operation.code().equals(applicable)) {
            throw new ModificationRefusee.MotifInapplicable(motif, operation);
        }
    }
}
