package ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure.web;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ReponseErreur;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.ConsulterIncidents;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.OuvrirIncident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Incident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.IncidentRefuse;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.ProcedureCompromission;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Incidents de sécurité de l'ICP (VS-155, VS-206), sur le connecteur interne seulement (mTLS) : la plateforme transmet
 * l'ouverture faite par une personne qu'elle a authentifiée, sous son identifiant opaque ; le rôle est vérifié ici.
 */
@RestController
@RequestMapping("/interne/v1/incidents")
public class IncidentControleur {

    private final OuvrirIncident ouvrir;
    private final ConsulterIncidents consulter;

    public IncidentControleur(OuvrirIncident ouvrir, ConsulterIncidents consulter) {
        this.ouvrir = ouvrir;
        this.consulter = consulter;
    }

    public record Ouverture(String cause, String site, String autorite, String description, String declarant) {
    }

    /** Procédure du plan de compromission : section et lien, chacun absent s'il n'est pas connu. */
    public record VueProcedure(String section, String adresse) {
        static VueProcedure de(ProcedureCompromission p) {
            return new VueProcedure(p.section().orElse(null), p.adresse().orElse(null));
        }
    }

    public record Vue(UUID id, String cause, boolean concerneUneCle, String site, String autorite, String description, String declarant,
                      Instant ouvertLe, VueProcedure procedure) {
        static Vue de(Incident i) {
            return new Vue(i.id(), i.cause().code(), i.cause().concerneUneCle(), i.perimetre().site().orElse(null),
                    i.perimetre().autorite().orElse(null), i.description().texte(), i.ouverture().par().identifiant(), i.ouverture().le(),
                    i.procedure().map(VueProcedure::de).orElse(null));
        }
    }

    @PostMapping
    public ResponseEntity<Vue> ouvrir(@RequestBody Ouverture o) {
        Incident incident = ouvrir.ouvrir(new OuvrirIncident.Demande(o.cause(), o.site(), o.autorite(), o.description(), o.declarant()));
        return ResponseEntity.status(HttpStatus.CREATED).body(Vue.de(incident));
    }

    /** Incidents non clos, plus récents d'abord. */
    @GetMapping
    public List<Vue> ouverts() {
        return consulter.ouverts().stream().map(Vue::de).toList();
    }

    /** Le message du domaine ne recopie jamais la valeur refusée (constat, identifiant). */
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> invalide(IllegalArgumentException e) {
        return ReponseErreur.de(HttpStatus.BAD_REQUEST, ReponseErreur.PARAMETRES_INVALIDES, "Demande invalide : " + e.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> malForme(HttpMessageNotReadableException e) {
        return ReponseErreur.de(HttpStatus.BAD_REQUEST, ReponseErreur.PARAMETRES_INVALIDES, "Demande invalide : corps mal formé.");
    }

    @ExceptionHandler(IncidentRefuse.HabilitationInsuffisante.class)
    ResponseEntity<Map<String, String>> nonHabilite(IncidentRefuse e) {
        return ReponseErreur.de(HttpStatus.FORBIDDEN, ReponseErreur.HABILITATION_INSUFFISANTE, e.getMessage());
    }

    @ExceptionHandler(IncidentRefuse.CauseInconnue.class)
    ResponseEntity<Map<String, String>> causeInconnue(IncidentRefuse e) {
        return ReponseErreur.de(HttpStatus.BAD_REQUEST, ReponseErreur.PARAMETRES_INVALIDES, e.getMessage());
    }

    /** Journal momentanément saturé ou autre état imprévu : son message peut nommer un élément interne, il n'est pas recopié. */
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<Map<String, String>> conflit(IllegalStateException e) {
        return ReponseErreur.de(HttpStatus.CONFLICT, ReponseErreur.CONFLIT, "Opération impossible dans l'état actuel du service ; réessayer.");
    }
}
