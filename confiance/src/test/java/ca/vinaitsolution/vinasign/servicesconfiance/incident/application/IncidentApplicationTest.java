package ca.vinaitsolution.vinasign.servicesconfiance.incident.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.CausesIncident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.JournalIncidents;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.application.port.RegistreIncidents;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.CauseIncident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.Incident;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.IncidentRefuse;
import ca.vinaitsolution.vinasign.servicesconfiance.incident.domain.PlanCompromission;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * VS-206 : seule une personne d'un rôle autorisé ouvre un incident, sur une cause active du référentiel ; l'ouverture
 * est consignée au journal avant d'être inscrite, et rien n'est inscrit si elle est refusée.
 */
class IncidentApplicationTest {

    private static final Instant MAINTENANT = Instant.parse("2027-03-10T14:31:02Z");
    private static final UUID ID = UUID.randomUUID();
    private static final Map<String, CauseIncident> CAUSES = Map.of(
            "cle-unite-horodatage", new CauseIncident("cle-unite-horodatage", true, Optional.of("3.2")),
            "derive-horloge", new CauseIncident("derive-horloge", false, Optional.empty()));

    private final List<String> ordre = new ArrayList<>();
    private final List<Incident> inscrits = new ArrayList<>();
    private int limiteDemandee;

    private final RegistreIncidents registre = new RegistreIncidents() {
        @Override
        public void ajouter(Incident incident) {
            ordre.add("registre");
            inscrits.add(incident);
        }

        @Override
        public List<Incident> ouverts(int limite) {
            limiteDemandee = limite;
            return List.copyOf(inscrits);
        }
    };
    private final JournalIncidents journal = incident -> ordre.add("journal:" + incident.reference());
    private final CausesIncident causes = code -> Optional.ofNullable(CAUSES.get(code));
    private final Map<String, Set<String>> habilitations = Map.of("officier-a", Set.of("officier-securite"),
            "operateur-b", Set.of("operateur-enregistrement"));

    private OuvrirIncident ouvrir(Set<String> autorises) {
        return new OuvrirIncident(new OuvrirIncident.Regles(causes, d -> habilitations.getOrDefault(d.identifiant(), Set.of()),
                new HashSet<>(autorises), new PlanCompromission("https://exploitation.exemple/plan")),
                new OuvrirIncident.Traces(registre, journal, () -> ID, Clock.fixed(MAINTENANT, ZoneOffset.UTC)));
    }

    private static OuvrirIncident.Demande demande(String cause, String declarant) {
        return new OuvrirIncident.Demande(cause, "b", "tsa-b", "Clé de l'unité TSA du site B exposée.", declarant);
    }

    @Test
    void l_officier_ouvre_un_incident_consigne_puis_inscrit_avec_la_procedure_du_plan() {
        Incident incident = ouvrir(Set.of("officier-securite")).ouvrir(demande("cle-unite-horodatage", "officier-a"));
        assertThat(incident.id()).isEqualTo(ID);
        assertThat(incident.ouverture().le()).isEqualTo(MAINTENANT);
        assertThat(incident.ouverture().par().identifiant()).isEqualTo("officier-a");
        assertThat(incident.perimetre().site()).contains("b");
        assertThat(incident.perimetre().autorite()).contains("tsa-b");
        assertThat(incident.description().texte()).isEqualTo("Clé de l'unité TSA du site B exposée.");
        assertThat(incident.procedure().orElseThrow().adresse()).contains("https://exploitation.exemple/plan#procedure-3-2");
        assertThat(ordre).containsExactly("journal:incident:" + ID, "registre");
        assertThat(inscrits).containsExactly(incident);
    }

    @Test
    void une_cause_qui_ne_concerne_pas_une_cle_n_indique_aucune_procedure() {
        assertThat(ouvrir(Set.of("officier-securite")).ouvrir(demande("derive-horloge", "officier-a")).procedure()).isEmpty();
    }

    @Test
    void refus_par_defaut_sans_role_autorise_rien_n_est_consigne_ni_inscrit() {
        OuvrirIncident cas = ouvrir(Set.of("officier-securite"));
        assertThatThrownBy(() -> cas.ouvrir(demande("derive-horloge", "operateur-b"))).isInstanceOf(IncidentRefuse.HabilitationInsuffisante.class);
        assertThatThrownBy(() -> cas.ouvrir(demande("derive-horloge", "inconnu"))).isInstanceOf(IncidentRefuse.HabilitationInsuffisante.class);
        assertThat(ordre).isEmpty();
    }

    @Test
    void les_roles_autorises_viennent_de_la_configuration() {
        OuvrirIncident cas = ouvrir(Set.of("officier-securite", "operateur-enregistrement"));
        assertThat(cas.ouvrir(demande("derive-horloge", "operateur-b")).ouverture().par().identifiant()).isEqualTo("operateur-b");
    }

    @Test
    void une_cause_inconnue_ou_un_constat_invalide_est_refuse_sans_trace() {
        OuvrirIncident cas = ouvrir(Set.of("officier-securite"));
        assertThatThrownBy(() -> cas.ouvrir(demande("cause-inventee", "officier-a"))).isInstanceOf(IncidentRefuse.CauseInconnue.class);
        assertThatThrownBy(() -> cas.ouvrir(new OuvrirIncident.Demande("derive-horloge", null, null, "écrire à x@y.ca", "officier-a")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cas.ouvrir(demande("derive-horloge", "Officier A"))).isInstanceOf(IllegalArgumentException.class);
        assertThat(ordre).isEmpty();
    }

    @Test
    void la_liste_des_incidents_ouverts_est_bornee() {
        ouvrir(Set.of("officier-securite")).ouvrir(demande("derive-horloge", "officier-a"));
        assertThat(new ConsulterIncidents(registre).ouverts()).hasSize(1);
        assertThat(limiteDemandee).isEqualTo(ConsulterIncidents.LISTE_MAXIMALE).isEqualTo(50);
    }

    @Test
    void les_roles_autorises_sont_copies() {
        Set<String> roles = new HashSet<>(Set.of("officier-securite"));
        OuvrirIncident.Regles regles = new OuvrirIncident.Regles(causes, d -> Set.of(), roles, new PlanCompromission(""));
        roles.add("auditeur");
        assertThat(regles.rolesAutorises()).containsExactly("officier-securite");
    }
}
