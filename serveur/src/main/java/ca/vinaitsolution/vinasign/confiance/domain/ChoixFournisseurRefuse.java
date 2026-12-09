package ca.vinaitsolution.vinasign.confiance.domain;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;

/** Choix d'un fournisseur de confiance refusé (VS-157) : rien n'est enregistré. */
public abstract sealed class ChoixFournisseurRefuse extends ErreurMetier {

    protected ChoixFournisseurRefuse(Nature nature, String type, String message) {
        super(nature, type, message);
    }

    public static final class Inconnu extends ChoixFournisseurRefuse {
        public Inconnu(String code) {
            super(Nature.INVALIDE, "fournisseur-confiance-inconnu", "Fournisseur de confiance inconnu ou inactif : « " + code + " ».");
        }
    }

    public static final class HorsJuridiction extends ChoixFournisseurRefuse {
        public HorsJuridiction(String code, String juridiction) {
            super(Nature.INVALIDE, "fournisseur-hors-juridiction", "Le fournisseur « " + code + " » ne couvre pas la juridiction « "
                    + juridiction + " ».");
        }
    }

    public static final class NonConfigure extends ChoixFournisseurRefuse {
        public NonConfigure(String code) {
            super(Nature.INVALIDE, "fournisseur-non-configure", "Le fournisseur « " + code
                    + " » n'a pas d'adaptateur configuré sur cette plateforme.");
        }
    }

    /** Référentiel mal tenu : aucune valeur par défaut ne couvre la juridiction. */
    public static final class AucunParDefaut extends ChoixFournisseurRefuse {
        public AucunParDefaut(String juridiction) {
            super(Nature.INTROUVABLE, "aucun-fournisseur-par-defaut", "Aucun fournisseur de confiance par défaut pour la juridiction « "
                    + juridiction + " ».");
        }
    }
}
