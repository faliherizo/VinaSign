package ca.vinaitsolution.vinasign.servicesconfiance.statut.application;

import java.time.Clock;
import java.util.List;

import ca.vinaitsolution.vinasign.servicesconfiance.statut.application.port.ProtocoleOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.application.port.SourceDesStatuts;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Interrogation;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.PolitiqueOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.PolitiqueOcsp.Decision;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.RefusOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Statut;

/**
 * Répond à une demande OCSP (VS-180). Toute issue est une réponse du protocole : demande illisible, AC non servie ou
 * module hors service donnent un refus encodé, jamais une erreur HTTP. Le répondeur ne garde aucun état : plusieurs
 * instances servent derrière l'équilibreur, le registre étant la seule source.
 */
public class RepondreOcsp {

    private final PolitiqueOcsp politique;
    private final ProtocoleOcsp protocole;
    private final SourceDesStatuts statuts;
    private final Clock horloge;

    public RepondreOcsp(PolitiqueOcsp politique, ProtocoleOcsp protocole, SourceDesStatuts statuts, Clock horloge) {
        this.politique = politique;
        this.protocole = protocole;
        this.statuts = statuts;
        this.horloge = horloge;
    }

    public byte[] repondre(byte[] demande) {
        List<Interrogation> interrogations;
        try {
            interrogations = protocole.lire(demande);
        } catch (ProtocoleOcsp.DemandeIllisible illisible) {
            return protocole.refuser(RefusOcsp.DEMANDE_MALFORMEE);
        }
        Decision decision = politique.decider(interrogations);
        if (decision instanceof Decision.Refuser refus) {
            return protocole.refuser(refus.motif());
        }
        String autorite = ((Decision.Repondre) decision).autorite();
        List<Statut> reponses = interrogations.stream().map(i -> statuts.statut(autorite, i.numero())).toList();
        try {
            return protocole.repondre(demande, autorite, reponses, politique.fenetre(horloge.instant()));
        } catch (ProtocoleOcsp.ReponseImpossible echec) {
            return protocole.refuser(RefusOcsp.ERREUR_INTERNE);
        }
    }
}
