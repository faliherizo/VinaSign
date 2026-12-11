package ca.vinaitsolution.vinasign.signature.application.port;

import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.OptionalLong;

/**
 * Usage d'horodatage par organisation et par mois, base de la facturation (VS-165). La réservation et le contrôle du
 * quota sont une seule opération atomique : deux demandes simultanées ne dépassent jamais le quota. La ventilation par
 * application cliente ne compte que les jetons effectivement remis.
 */
public interface MesureHorodatages {

    /** Horodatages remis à une application cliente dans le mois, et instant du dernier. */
    record ParApplication(String client, long horodatages, Instant dernierAppel) {
    }

    /** Compte un horodatage du mois si le quota le permet ; faux sinon, rien n'est compté. */
    boolean reserver(IdentifiantOrganisation organisation, YearMonth mois, OptionalLong quota);

    /** Rend une réservation dont l'horodatage a échoué : seul un jeton remis est facturé. */
    void liberer(IdentifiantOrganisation organisation, YearMonth mois);

    long compte(IdentifiantOrganisation organisation, YearMonth mois);

    /** Attribue un jeton remis à l'application cliente qui l'a demandé. */
    void attribuer(IdentifiantOrganisation organisation, YearMonth mois, String client, Instant le);

    /** Ventilation du mois par application cliente, la plus consommatrice d'abord. */
    List<ParApplication> parApplication(IdentifiantOrganisation organisation, YearMonth mois);
}
