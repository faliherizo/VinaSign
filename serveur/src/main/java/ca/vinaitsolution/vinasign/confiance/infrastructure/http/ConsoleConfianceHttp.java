package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.CertificatEmis;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.FiltreJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.IncidentConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OperationControlee;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OuvertureIncident;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.PageJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ValeurReferentielConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.VerdictExportJournal;
import org.springframework.http.HttpStatus;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.VerificationJournal;
import ca.vinaitsolution.vinasign.confiance.application.port.ControleConfiance;
import ca.vinaitsolution.vinasign.confiance.application.port.IncidentsConfiance;
import ca.vinaitsolution.vinasign.confiance.application.port.JournalConfiance;
import ca.vinaitsolution.vinasign.confiance.application.port.ReferentielsConfiance;
import ca.vinaitsolution.vinasign.confiance.application.port.RegistreConfiance;
import ca.vinaitsolution.vinasign.confiance.domain.OperationConfianceRefusee;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriBuilder;

/**
 * Connecteur interne des services de confiance (mTLS) pour la console d'exploitation : registre, double contrôle,
 * journal et référentiels. Le client porte le certificat de la plateforme ; chaque personne est désignée par son
 * identifiant opaque, et les services vérifient eux-mêmes son habilitation.
 */
public class ConsoleConfianceHttp implements RegistreConfiance, ControleConfiance, JournalConfiance, ReferentielsConfiance, IncidentsConfiance {

    private static final String OPERATIONS = "/interne/v1/controle/operations";
    private static final String JOURNAL = "/interne/v1/journal";
    private static final String INCIDENTS = "/interne/v1/incidents";
    private static final RefusServicesConfiance REFUS = new RefusServicesConfiance();

    record Proposition(String nature, Map<String, String> parametres, String proposeur) {
    }

    record Decision(String decideur) {
    }

    record Declaration(String cause, String site, String autorite, String description, String declarant) {
    }

    private final RestClient client;

    public ConsoleConfianceHttp(RestClient client) {
        this.client = client;
    }

    @Override
    public List<CertificatEmis> rechercher(String numero) {
        try {
            return liste(() -> client.get().uri("/interne/v1/certificats/{numero}", numero).accept(MediaType.APPLICATION_JSON).retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, REFUS).body(new ParameterizedTypeReference<List<CertificatEmis>>() { }));
        } catch (OperationConfianceRefusee absent) {
            if (!"confiance-introuvable".equals(absent.type())) {
                throw absent;
            }
            return List.of();
        }
    }

    @Override
    public OperationControlee proposer(String nature, Map<String, String> parametres, String proposeur) {
        return lue(client.post().uri(OPERATIONS).contentType(MediaType.APPLICATION_JSON).body(new Proposition(nature, parametres, proposeur))
                .retrieve().onStatus(HttpStatusCode::is4xxClientError, REFUS).body(OperationControlee.class));
    }

    @Override
    public List<OperationControlee> enAttente(String nature) {
        return liste(() -> client.get().uri(u -> u.path(OPERATIONS).queryParam("etat", "proposee").queryParam("nature", nature).build())
                .accept(MediaType.APPLICATION_JSON).retrieve().onStatus(HttpStatusCode::is4xxClientError, REFUS)
                .body(new ParameterizedTypeReference<List<OperationControlee>>() { }));
    }

    @Override
    public OperationControlee consulter(UUID id) {
        return lue(client.get().uri(OPERATIONS + "/{id}", id).accept(MediaType.APPLICATION_JSON).retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, REFUS).body(OperationControlee.class));
    }

    @Override
    public OperationControlee approuver(UUID id, String decideur) {
        return decider(id, "approbation", decideur);
    }

    @Override
    public OperationControlee rejeter(UUID id, String decideur) {
        return decider(id, "rejet", decideur);
    }

    private OperationControlee decider(UUID id, String decision, String decideur) {
        return lue(client.post().uri(OPERATIONS + "/{id}/{decision}", id, decision).contentType(MediaType.APPLICATION_JSON)
                .body(new Decision(decideur)).retrieve().onStatus(HttpStatusCode::is4xxClientError, REFUS).body(OperationControlee.class));
    }

    @Override
    public PageJournal entrees(FiltreJournal filtre) {
        PageJournal page = client.get().uri(u -> filtrer(u.path(JOURNAL + "/entrees"), filtre).build()).accept(MediaType.APPLICATION_JSON)
                .retrieve().onStatus(HttpStatusCode::is4xxClientError, REFUS).body(PageJournal.class);
        return page == null ? new PageJournal(List.of(), null) : page;
    }

    private static UriBuilder filtrer(UriBuilder u, FiltreJournal f) {
        u.queryParam("limite", f.limite());
        if (f.operation() != null) {
            u.queryParam("operation", f.operation());
        }
        if (f.du() != null) {
            u.queryParam("du", f.du());
        }
        if (f.au() != null) {
            u.queryParam("au", f.au());
        }
        if (f.avant() != null) {
            u.queryParam("avant", f.avant());
        }
        return u;
    }

    @Override
    public VerificationJournal verification() {
        return Objects.requireNonNull(client.get().uri(JOURNAL + "/verification").accept(MediaType.APPLICATION_JSON).retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, REFUS).body(VerificationJournal.class), "Vérification du journal sans réponse.");
    }

    /** Un 503 dit que VinaSign Time n'a pas scellé l'export : son code est traduit comme un refus. */
    @Override
    public byte[] exporter(long depuis, int limite) {
        byte[] export = client.get().uri(u -> u.path(JOURNAL).queryParam("depuis", depuis).queryParam("limite", limite).build())
                .accept(MediaType.APPLICATION_JSON).retrieve()
                .onStatus(s -> s.is4xxClientError() || s.isSameCodeAs(HttpStatus.SERVICE_UNAVAILABLE), REFUS).body(byte[].class);
        return export == null ? new byte[0] : export;
    }

    @Override
    public VerdictExportJournal verifierExport(byte[] export) {
        return Objects.requireNonNull(client.post().uri(JOURNAL + "/export/verification").contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON).body(export).retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, REFUS).body(VerdictExportJournal.class), "Vérification de l'export sans réponse.");
    }

    @Override
    public List<ValeurReferentielConfiance> valeurs(String type) {
        return liste(() -> client.get().uri("/interne/v1/referentiels/{type}", type).accept(MediaType.APPLICATION_JSON).retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, REFUS).body(new ParameterizedTypeReference<List<ValeurReferentielConfiance>>() { }));
    }

    @Override
    public IncidentConfiance ouvrir(OuvertureIncident o, String declarant) {
        IncidentConfiance incident = client.post().uri(INCIDENTS).contentType(MediaType.APPLICATION_JSON)
                .body(new Declaration(o.cause(), o.site(), o.autorite(), o.description(), declarant))
                .retrieve().onStatus(HttpStatusCode::is4xxClientError, REFUS).body(IncidentConfiance.class);
        if (incident == null || incident.id() == null) {
            throw new IllegalStateException("Réponse de l'ouverture d'incident incomplète.");
        }
        return incident;
    }

    @Override
    public List<IncidentConfiance> ouverts() {
        return liste(() -> client.get().uri(INCIDENTS).accept(MediaType.APPLICATION_JSON).retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, REFUS).body(new ParameterizedTypeReference<List<IncidentConfiance>>() { }));
    }

    private static <T> List<T> liste(Supplier<List<T>> appel) {
        List<T> lus = appel.get();
        return lus == null ? List.of() : List.copyOf(lus);
    }

    static OperationControlee lue(OperationControlee operation) {
        if (operation == null || operation.id() == null || operation.etat() == null) {
            throw new IllegalStateException("Réponse du double contrôle incomplète.");
        }
        return operation;
    }
}
