package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.application.port.NumerosDeSerie;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage.DemandeIllisible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage.JetonImpossible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.SourceDeTemps;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.Decision;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.DemandeHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MotifRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;

/**
 * Répond à une demande RFC 3161 (VS-160). Toute demande reçoit une réponse du protocole, jeton ou refus motivé : une
 * demande illisible rend {@code badDataFormat}, un module qui ne signe pas {@code systemFailure} (RFC 3161 § 2.4.2),
 * jamais une erreur HTTP sans corps.
 */
public class Horodater {

    private final PolitiqueHorodatage politique;
    private final SourceDeTemps temps;
    private final ProtocoleHorodatage protocole;
    private final NumerosDeSerie numeros;

    public Horodater(PolitiqueHorodatage politique, SourceDeTemps temps, ProtocoleHorodatage protocole, NumerosDeSerie numeros) {
        this.politique = politique;
        this.temps = temps;
        this.protocole = protocole;
        this.numeros = numeros;
    }

    public byte[] repondre(byte[] corps) {
        DemandeHorodatage demande;
        try {
            demande = protocole.lire(corps);
        } catch (DemandeIllisible illisible) {
            return protocole.refuser(MotifRefus.DEMANDE_MALFORMEE);
        }
        return switch (politique.decider(demande, temps.mesurer())) {
            case Decision.Emettre emettre -> emettre(demande, emettre);
            case Decision.Refuser refus -> protocole.refuser(refus.motif());
        };
    }

    private byte[] emettre(DemandeHorodatage demande, Decision.Emettre decision) {
        try {
            return protocole.emettre(demande, numeros.suivant(), decision.instant());
        } catch (JetonImpossible panne) {
            return protocole.refuser(MotifRefus.ECHEC_SYSTEME);
        }
    }
}
