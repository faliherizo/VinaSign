package ca.vinaitsolution.vinasign.servicesconfiance.statut.application.port;

import java.util.List;

import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Fenetre;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Interrogation;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.RefusOcsp;
import ca.vinaitsolution.vinasign.servicesconfiance.statut.domain.Statut;

/** Encodage RFC 6960 : lecture des demandes, réponse signée par le délégué de l'AC, refus sans signature. */
public interface ProtocoleOcsp {

    /** @throws DemandeIllisible si la demande n'est pas une OCSPRequest valide (nonce hors 1 à 32 octets compris) */
    List<Interrogation> lire(byte[] demande);

    /** Statuts dans l'ordre des interrogations ; nonce de la demande repris. */
    byte[] repondre(byte[] demande, String autorite, List<Statut> statuts, Fenetre fenetre);

    byte[] refuser(RefusOcsp motif);

    final class DemandeIllisible extends IllegalArgumentException {
        public DemandeIllisible(Throwable cause) {
            super("Demande OCSP illisible.", cause);
        }
    }

    final class ReponseImpossible extends IllegalStateException {
        public ReponseImpossible(Throwable cause) {
            super("Réponse OCSP impossible à signer.", cause);
        }
    }
}
