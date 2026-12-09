package ca.vinaitsolution.vinasign.signature.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.time.YearMonth;
import java.util.OptionalLong;

/**
 * Usage d'horodatage par organisation et par mois, base de la facturation (VS-165). La réservation et le contrôle du
 * quota sont une seule opération atomique : deux demandes simultanées ne dépassent jamais le quota.
 */
public interface MesureHorodatages {

    /** Compte un horodatage du mois si le quota le permet ; faux sinon, rien n'est compté. */
    boolean reserver(IdentifiantOrganisation organisation, YearMonth mois, OptionalLong quota);

    /** Rend une réservation dont l'horodatage a échoué : seul un jeton remis est facturé. */
    void liberer(IdentifiantOrganisation organisation, YearMonth mois);

    long compte(IdentifiantOrganisation organisation, YearMonth mois);
}
