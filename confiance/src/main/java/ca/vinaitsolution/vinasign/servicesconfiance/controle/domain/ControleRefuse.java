package ca.vinaitsolution.vinasign.servicesconfiance.controle.domain;

/** Refus d'une règle du double contrôle (VS-156). */
public class ControleRefuse extends RuntimeException {

    public ControleRefuse(String message) {
        super(message);
    }

    /** Le décideur n'a pas le rôle exigé par la nature de l'opération. */
    public static final class HabilitationInsuffisante extends ControleRefuse {
        public HabilitationInsuffisante(String role) {
            super("Rôle « " + role + " » exigé pour cette opération.");
        }
    }

    /** L'approbateur est la personne qui a proposé : le double contrôle exige deux personnes distinctes. */
    public static final class MemePersonne extends ControleRefuse {
        public MemePersonne() {
            super("L'approbation exige une personne distincte de celle qui a proposé.");
        }
    }

    /** Déjà approuvée ou rejetée. */
    public static final class DejaDecidee extends ControleRefuse {
        public DejaDecidee() {
            super("Opération déjà décidée.");
        }
    }

    /** Le délai d'approbation est échu. */
    public static final class Expiree extends ControleRefuse {
        public Expiree() {
            super("Délai d'approbation échu : proposer de nouveau.");
        }
    }
}
