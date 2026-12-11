package ca.vinaitsolution.vinasign.servicesconfiance.incident.application;

import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.CausesIncident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.JournalIncidents;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.RegistreIncidents;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.RolesDeclarant;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Declarant;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.DescriptionIncident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Incident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.IncidentRefuse;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Perimetre;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.PlanCompromission;
import java.time.Clock;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Ouvre un incident de sécurité (plan de compromission § 2, VS-206) : refus par défaut, seule une personne d'un rôle
 * autorisé l'ouvre ; la cause vient du référentiel. L'ouverture est consignée au journal chaîné avant d'être inscrite :
 * un incident n'existe jamais sans trace. Rien n'est publié sur la page d'état publique.
 */
public class OuvrirIncident {

    /** Référentiel des causes, habilitations, rôles autorisés (configuration) et plan de compromission. */
    public record Regles(CausesIncident causes, RolesDeclarant roles, Set<String> rolesAutorises, PlanCompromission plan) {
        public Regles {
            rolesAutorises = Set.copyOf(rolesAutorises);
        }
    }

    /** Registre, journal, identifiants et horloge. */
    public record Traces(RegistreIncidents registre, JournalIncidents journal, Supplier<UUID> identifiants, Clock horloge) {
    }

    /** Ce que la personne déclare ; site et autorité facultatifs. */
    public record Demande(String cause, String site, String autorite, String description, String declarant) {
    }

    private final Regles regles;
    private final Traces traces;

    public OuvrirIncident(Regles regles, Traces traces) {
        this.regles = regles;
        this.traces = traces;
    }

    /**
     * @throws IncidentRefuse.HabilitationInsuffisante si la personne n'a aucun rôle autorisé
     * @throws IncidentRefuse.CauseInconnue            si la cause n'est pas active au référentiel
     * @throws IllegalArgumentException                si le déclarant, le périmètre ou le constat sont invalides
     */
    public Incident ouvrir(Demande d) {
        Declarant declarant = new Declarant(d.declarant());
        if (Collections.disjoint(regles.roles().roles(declarant), regles.rolesAutorises())) {
            throw new IncidentRefuse.HabilitationInsuffisante();
        }
        Incident incident = Incident.ouvrir(traces.identifiants().get(),
                regles.causes().active(d.cause()).orElseThrow(IncidentRefuse.CauseInconnue::new),
                Perimetre.de(d.site(), d.autorite()), new DescriptionIncident(d.description()),
                new Incident.Ouverture(declarant, traces.horloge().instant()), regles.plan());
        traces.journal().ouvert(incident);
        traces.registre().ajouter(incident);
        return incident;
    }
}
