package ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application;

import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port.ActionsCeremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port.ArchiveCeremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port.Officiants;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.application.port.Officiants.Attestation;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.Ceremonie;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.CeremonieRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.EtapeScript;
import ca.vinaitsolution.vinasign.servicesconfiance.ceremonie.domain.ProcesVerbal;
import java.time.Clock;
import java.util.Optional;

/**
 * Conduit une cérémonie ouverte jusqu'à son procès-verbal (VS-154) : chaque étape est exécutée, puis attestée. Une
 * attestation refusée est redemandée, trois fois au plus : l'action, déjà faite, n'est jamais rejouée.
 */
public class ConduireCeremonie {

    static final int ESSAIS = 3;

    private final ActionsCeremonie actions;
    private final Officiants officiants;
    private final ArchiveCeremonie archive;
    private final Clock horloge;

    public ConduireCeremonie(ActionsCeremonie actions, Officiants officiants, ArchiveCeremonie archive, Clock horloge) {
        this.actions = actions;
        this.officiants = officiants;
        this.archive = archive;
        this.horloge = horloge;
    }

    public ProcesVerbal conduire(Ceremonie ceremonie) {
        for (Optional<EtapeScript> etape = ceremonie.prochaine(); etape.isPresent(); etape = ceremonie.prochaine()) {
            attester(ceremonie, etape.get(), actions.executer(etape.get()));
        }
        ProcesVerbal pv = ceremonie.cloturer(horloge.instant());
        archive.deposer(pv);
        return pv;
    }

    private void attester(Ceremonie ceremonie, EtapeScript etape, String resultat) {
        CeremonieRefusee dernier = null;
        for (int essai = 0; essai < ESSAIS; essai++) {
            Attestation attestation = officiants.attester(etape, resultat);
            try {
                ceremonie.consigner(etape.code(), attestation.executant(), attestation.temoin(), resultat, horloge.instant());
                return;
            } catch (CeremonieRefusee refus) {
                officiants.signaler(refus.getMessage());
                dernier = refus;
            }
        }
        throw dernier;
    }
}
