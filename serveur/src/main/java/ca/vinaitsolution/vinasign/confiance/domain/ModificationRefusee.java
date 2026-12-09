package ca.vinaitsolution.vinasign.confiance.domain;

import ca.vinaitsolution.vinasign.commun.domain.ErreurMetier;

/** Modification de la liste de confiance refusée : rien n'est consigné. */
public abstract sealed class ModificationRefusee extends ErreurMetier {

    protected ModificationRefusee(Nature nature, String type, String message) {
        super(nature, type, message);
    }

    public static final class AncreDejaPresente extends ModificationRefusee {
        public AncreDejaPresente(EmpreinteAncre empreinte) {
            super(Nature.CONFLIT, "ancre-deja-presente", "Ancre déjà dans la liste de confiance : " + empreinte.hex() + ".");
        }
    }

    public static final class AncreAbsente extends ModificationRefusee {
        public AncreAbsente(EmpreinteAncre empreinte) {
            super(Nature.INTROUVABLE, "ancre-absente", "Ancre absente de la liste de confiance : " + empreinte.hex() + ".");
        }
    }

    public static final class CertificatNonAncre extends ModificationRefusee {
        public CertificatNonAncre(String raison) {
            super(Nature.INVALIDE, "certificat-non-ancre", "Ce certificat ne peut pas être une ancre : " + raison + ".");
        }
    }

    public static final class MotifInapplicable extends ModificationRefusee {
        public MotifInapplicable(String motif, OperationListe operation) {
            super(Nature.INVALIDE, "motif-inapplicable", "Le motif « " + motif + " » ne s'applique pas à l'opération « "
                    + operation.code() + " ».");
        }
    }

    public static final class ListeModifieeEntreTemps extends ModificationRefusee {
        public ListeModifieeEntreTemps(long version) {
            super(Nature.CONFLIT, "liste-modifiee-entre-temps", "La version " + version
                    + " de la liste de confiance a déjà été écrite : relire la liste avant de la modifier.");
        }
    }
}
