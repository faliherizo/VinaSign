package ca.vinaitsolution.vinasign.confiance.infrastructure.web;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.CertificatEmis;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.DemandeRevocation;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ExploitationConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.FiltreJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.IncidentConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.IncidentSuivi;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OuvertureIncident;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.JournalConsulte;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.RevocationSuivie;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ValeurReferentielConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.VerificationJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ConsulterJournalConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.VerdictExportJournal;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import ca.vinaitsolution.vinasign.confiance.domain.OperationConfianceRefusee;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Console d'exploitation de la confiance (VS-ADR-016) : supervision et incidents, révocations à double contrôle, journal. Rôles de la
 * plateforme accordés seulement après une authentification multifacteur ; les services de confiance vérifient encore
 * l'habilitation de chaque personne. Sans services raccordés, chaque route répond « introuvable » avec un type stable.
 */
@RestController
@RequestMapping("/api/v1/platform/trust")
public class ConsoleConfianceController {

    private static final String LECTEURS = "hasAnyRole('officier-securite', 'operateur-enregistrement', 'auditeur-interne')";
    private static final String OFFICIER = "hasRole('officier-securite')";
    private static final String JOURNAL = "hasAnyRole('officier-securite', 'auditeur-interne')";

    public record Revocation(@NotBlank @Pattern(regexp = "[a-z0-9][a-z0-9-]{0,59}") String autorite, @NotBlank String numero,
                             @NotBlank @Pattern(regexp = "[a-z0-9][a-z0-9-]{0,59}") String motif, Instant dateCompromission) {
    }

    /**
     * Incident déclaré depuis la supervision : cause et périmètre en codes, constat borné. Les services de confiance
     * refusent en plus un constat qui contient un courriel ; il n'est ni journalisé ni recopié dans un refus.
     */
    public record DeclarationIncident(@NotBlank @Pattern(regexp = "[a-z][a-z0-9-]{1,59}") String cause,
                           @Pattern(regexp = "[a-z0-9][a-z0-9-]{0,59}") String site,
                           @Pattern(regexp = "[a-z0-9][a-z0-9-]{0,59}") String autorite,
                           @NotBlank @Size(max = 500) String description) {
    }

    private final ObjectProvider<ExploitationConfiance> exploitation;

    public ConsoleConfianceController(ObjectProvider<ExploitationConfiance> exploitation) {
        this.exploitation = exploitation;
    }

    private ExploitationConfiance console() {
        ExploitationConfiance e = exploitation.getIfAvailable();
        if (e == null) {
            throw OperationConfianceRefusee.consoleInactive();
        }
        return e;
    }

    @GetMapping("/supervision")
    @PreAuthorize(LECTEURS)
    public List<SupervisionSite> supervision() {
        return console().superviser().sites();
    }

    @GetMapping("/referentials/{type}")
    @PreAuthorize(LECTEURS)
    public List<ValeurReferentielConfiance> referentiel(@PathVariable @Pattern(regexp = "[a-z0-9-]{1,60}") String type) {
        return console().referentiels().valeurs(type);
    }

    @GetMapping("/certificates/{numero}")
    @PreAuthorize(OFFICIER)
    public List<CertificatEmis> certificat(@PathVariable String numero) {
        return console().revocations().rechercher(numero);
    }

    @GetMapping("/revocations")
    @PreAuthorize(OFFICIER)
    public List<RevocationSuivie> revocationsEnAttente() {
        return console().revocations().enAttente();
    }

    @GetMapping("/revocations/{id}")
    @PreAuthorize(OFFICIER)
    public RevocationSuivie revocation(@PathVariable UUID id) {
        return console().revocations().consulter(id);
    }

    @PostMapping("/revocations")
    @PreAuthorize(OFFICIER)
    public ResponseEntity<RevocationSuivie> demander(@Valid @RequestBody Revocation r) {
        ExploitationConfiance c = console();
        UUID id = c.demander().executer(new DemandeRevocation(r.autorite(), r.numero(), r.motif(), r.dateCompromission())).id();
        return ResponseEntity.status(HttpStatus.CREATED).body(c.revocations().consulter(id));
    }

    @PostMapping("/revocations/{id}/confirmation")
    @PreAuthorize(OFFICIER)
    public RevocationSuivie confirmer(@PathVariable UUID id) {
        ExploitationConfiance c = console();
        c.decider().confirmer(id);
        return c.revocations().consulter(id);
    }

    @PostMapping("/revocations/{id}/rejection")
    @PreAuthorize(OFFICIER)
    public RevocationSuivie rejeter(@PathVariable UUID id) {
        ExploitationConfiance c = console();
        c.decider().rejeter(id);
        return c.revocations().consulter(id);
    }

    /** Incidents de sécurité ouverts (VS-206), lus par les trois rôles de la console. */
    @GetMapping("/incidents")
    @PreAuthorize(LECTEURS)
    public List<IncidentSuivi> incidents() {
        return console().incidents().ouverts();
    }

    /**
     * « Ouvrir l'incident » (maquette 01) : réservé à l'officier de sécurité, comme le plan de compromission le prévoit
     * (§ 2). L'incident reste interne ; rien n'est publié sur la page d'état publique.
     */
    @PostMapping("/incidents")
    @PreAuthorize(OFFICIER)
    public ResponseEntity<IncidentSuivi> ouvrirIncident(@Valid @RequestBody DeclarationIncident i) {
        ExploitationConfiance c = console();
        IncidentConfiance ouvert = c.ouvrirIncident().executer(new OuvertureIncident(i.cause(), i.site(), i.autorite(), i.description()));
        return ResponseEntity.status(HttpStatus.CREATED).body(c.incidents().suivi(ouvert));
    }

    @GetMapping("/journal")
    @PreAuthorize(JOURNAL)
    public JournalConsulte journal(@RequestParam(required = false) @Pattern(regexp = "[a-z0-9-]{1,60}") String operation,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate du,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate au,
                                   @RequestParam(required = false) Long avant, @RequestParam(defaultValue = "50") int limite) {
        return console().journal().entrees(new FiltreJournal(operation, du, au, avant, limite));
    }

    @GetMapping("/journal/verification")
    @PreAuthorize(JOURNAL)
    public VerificationJournal verification() {
        return console().journal().verifier();
    }

    /**
     * Vérifie un export du journal déposé (le fichier produit par l'export signé, tel quel). Le corps est lu borné : au-delà
     * de la taille admise, refus sans le lire davantage ; son contenu n'est ni conservé ni journalisé.
     */
    @PostMapping(path = "/journal/export/verification", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize(JOURNAL)
    public VerdictExportJournal verifierExport(HttpServletRequest requete) throws IOException {
        ExploitationConfiance c = console();
        try (InputStream corps = requete.getInputStream()) {
            return c.journal().verifierExport(corps.readNBytes(ConsulterJournalConfiance.TAILLE_MAXIMALE_EXPORT + 1));
        }
    }

    @GetMapping("/journal/export")
    @PreAuthorize(JOURNAL)
    public ResponseEntity<byte[]> exporter(@RequestParam(defaultValue = "1") long depuis, @RequestParam(defaultValue = "1000") int limite) {
        byte[] export = console().journal().exporter(depuis, limite);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename("journal-confiance.json").build().toString())
                .body(export);
    }
}
