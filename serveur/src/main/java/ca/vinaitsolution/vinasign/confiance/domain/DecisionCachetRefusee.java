package ca.vinaitsolution.vinasign.confiance.domain;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;

/**
 * Décision d'un opérateur d'enregistrement sur un cachet d'organisation refusée (VS-172) : cachet qui n'attend pas de
 * décision, opérateur qui est aussi le demandeur, demande déjà décidée ou motif inconnu de l'autorité.
 */
public final class DecisionCachetRefusee extends ErreurMetier {

    private DecisionCachetRefusee(Nature nature, String type, String message) {
        super(nature, type, message);
    }

    /** Plateforme sans services de confiance ({@code vinasign.confiance.cachets.actif}) : aucun cachet à décider. */
    public static DecisionCachetRefusee cachetsInactifs() {
        return new DecisionCachetRefusee(Nature.INTROUVABLE, "cachets-organisation-inactifs",
                "Les cachets d'organisation émis par l'AC Vina ne sont pas activés sur cette plateforme.");
    }

    public static DecisionCachetRefusee sansDemandeEnAttente() {
        return new DecisionCachetRefusee(Nature.INTROUVABLE, "cachet-sans-demande-en-attente", "Aucune demande de cachet en attente sous cet identifiant.");
    }

    /** Double contrôle : qui a validé l'organisation ne peut pas approuver son cachet. */
    public static DecisionCachetRefusee approbateurNonDistinct() {
        return new DecisionCachetRefusee(Nature.INTERDIT, "approbateur-non-distinct", "L'approbateur doit différer du demandeur du cachet.");
    }

    public static DecisionCachetRefusee dejaDecidee() {
        return new DecisionCachetRefusee(Nature.CONFLIT, "demande-deja-decidee", "Cette demande de cachet a déjà été décidée.");
    }

    public static DecisionCachetRefusee motifInconnu() {
        return new DecisionCachetRefusee(Nature.INVALIDE, "motif-refus-inconnu", "Motif de refus inconnu de l'autorité d'enregistrement.");
    }
}
