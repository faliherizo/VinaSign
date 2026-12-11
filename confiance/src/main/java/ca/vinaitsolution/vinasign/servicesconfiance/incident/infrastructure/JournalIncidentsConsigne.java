package ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure;

import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.JournalIncidents;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Incident;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.CodeOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Details;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.domain.Reference;
import java.util.Map;
import java.util.TreeMap;

/**
 * Consigne l'ouverture d'un incident (code {@code incident-ouvert}) : qui, quand, la cause, le périmètre et la section du
 * plan de compromission indiquée. Le constat, texte libre, reste dans le registre des incidents.
 */
public final class JournalIncidentsConsigne implements JournalIncidents {

    private static final CodeOperation OUVERT = new CodeOperation("incident-ouvert");

    private final ConsignerOperation consigner;

    public JournalIncidentsConsigne(ConsignerOperation consigner) {
        this.consigner = consigner;
    }

    @Override
    public void ouvert(Incident incident) {
        Map<String, String> details = new TreeMap<>();
        details.put("cause", incident.cause().code());
        incident.perimetre().site().ifPresent(s -> details.put("site", s));
        incident.perimetre().autorite().ifPresent(a -> details.put("autorite", a));
        incident.procedure().ifPresent(p -> details.put("procedure", p.section().orElse("plan")));
        consigner.consigner(OUVERT, new Reference(incident.ouverture().par().reference()), new Reference(incident.reference()), new Details(details));
    }
}
