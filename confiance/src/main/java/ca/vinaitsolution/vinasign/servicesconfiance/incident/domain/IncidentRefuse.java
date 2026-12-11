package ca.vinaitsolution.vinasign.servicesconfiance.incident.domain;

/** Ouverture d'un incident refusée par une règle du service. */
public class IncidentRefuse extends RuntimeException {

    public IncidentRefuse(String message) {
        super(message);
    }

    /** La personne n'a aucun des rôles qui ouvrent un incident (plan de compromission § 2 : l'officier de sécurité). */
    public static final class HabilitationInsuffisante extends IncidentRefuse {
        public HabilitationInsuffisante() {
            super("Rôle d'officier de sécurité exigé pour ouvrir un incident de sécurité.");
        }
    }

    /** Cause absente du référentiel ou désactivée ; le code n'est pas recopié, il vient de l'appelant. */
    public static final class CauseInconnue extends IncidentRefuse {
        public CauseInconnue() {
            super("Cause d'incident inconnue ou désactivée.");
        }
    }
}
