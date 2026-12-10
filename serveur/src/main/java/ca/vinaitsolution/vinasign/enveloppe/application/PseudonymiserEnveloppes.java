package ca.vinaitsolution.vinasign.enveloppe.application;

import ca.vinaitsolution.vinasign.commun.application.port.GenerateurIdentifiant;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.enveloppe.application.port.ConservationEnveloppes;
import ca.vinaitsolution.vinasign.enveloppe.application.port.ConservationEnveloppes.EnveloppeEchue;
import ca.vinaitsolution.vinasign.enveloppe.application.port.SuppressionDocuments;
import ca.vinaitsolution.vinasign.enveloppe.domain.EvenementEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.IdentifiantEnveloppe;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Pseudonymisation à l'échéance de conservation (VS-112), par la plateforme. Les renseignements personnels quittent la
 * base ; le journal de preuve, qui ne porte que des identifiants et des empreintes, reste entier et vérifiable. Les
 * objets du stockage sont ensuite supprimés ; un objet encore sous verrou WORM est retenté plus tard, jamais forcé.
 */
public class PseudonymiserEnveloppes {

    static final String ACTEUR = "plateforme:conservation";
    static final String EVENEMENT = "enveloppe-pseudonymisee";

    private final ConservationEnveloppes conservation;
    private final SuppressionDocuments stockage;
    private final GenerateurIdentifiant identifiants;
    private final Clock horloge;
    private final Reglages reglages;

    public PseudonymiserEnveloppes(ConservationEnveloppes conservation, SuppressionDocuments stockage, GenerateurIdentifiant identifiants,
                                   Clock horloge, Reglages reglages) {
        this.conservation = conservation;
        this.stockage = stockage;
        this.identifiants = identifiants;
        this.horloge = horloge;
        this.reglages = reglages;
    }

    public Bilan executer() {
        Instant maintenant = horloge.instant();
        int pseudonymisees = 0;
        for (EnveloppeEchue e : conservation.echues(maintenant, reglages.lot())) {
            if (conservation.pseudonymiser(new EvenementEnveloppe(identifiants.suivant(), new IdentifiantEnveloppe(e.enveloppe()),
                    new IdentifiantOrganisation(e.organisation()), EVENEMENT, ACTEUR, maintenant, Map.of()))) {
                pseudonymisees++;
            }
        }
        return new Bilan(pseudonymisees, supprimerObjets(maintenant));
    }

    private int supprimerObjets(Instant maintenant) {
        int supprimes = 0;
        for (String cle : conservation.objetsDus(maintenant, reglages.lot())) {
            try {
                stockage.supprimer(cle);
                conservation.objetSupprime(cle);
                supprimes++;
            } catch (SuppressionDocuments.ObjetVerrouille verrou) {
                conservation.reporter(cle, maintenant.plus(reglages.nouvelEssai()));
            }
        }
        return supprimes;
    }

    /** Taille d'un lot et délai avant de retenter un objet encore verrouillé. */
    public record Reglages(int lot, Duration nouvelEssai) {

        public Reglages {
            if (lot < 1 || nouvelEssai.isNegative() || nouvelEssai.isZero()) {
                throw new IllegalArgumentException("Lot et délai de nouvel essai doivent être positifs.");
            }
        }
    }

    public record Bilan(int pseudonymisees, int objetsSupprimes) {
    }
}
