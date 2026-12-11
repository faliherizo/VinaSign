package ca.vinaitsolution.vinasign.servicesconfiance.incident.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** VS-206 : invariants d'un incident de sécurité, de sa cause, de son constat et de la procédure indiquée. */
class IncidentDomaineTest {

    private static final CauseIncident CLE_TSA = new CauseIncident("cle-unite-horodatage", true, Optional.of("3.2"));
    private static final CauseIncident CLE_SANS_SECTION = new CauseIncident("acces-module", true, Optional.empty());
    private static final CauseIncident DERIVE = new CauseIncident("derive-horloge", false, Optional.empty());
    private static final PlanCompromission PLAN = new PlanCompromission("https://exploitation.exemple/plan-compromission");
    private static final Incident.Ouverture OUVERTURE = new Incident.Ouverture(new Declarant("officier-a"), Instant.EPOCH);

    @Test
    void une_cause_porte_un_code_et_une_section_du_plan_bien_formes() {
        assertThat(CLE_TSA.section()).contains("3.2");
        assertThat(new CauseIncident("ab", true, Optional.of("3")).section()).contains("3");
        assertThat(new CauseIncident("a-1", true, Optional.of("10.12.3")).code()).isEqualTo("a-1");
        assertThatThrownBy(() -> new CauseIncident(null, false, Optional.empty())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CauseIncident("a", false, Optional.empty())).as("deux caractères au moins").isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CauseIncident("Majuscule", false, Optional.empty())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CauseIncident("1abc", false, Optional.empty())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CauseIncident("ab", true, Optional.of("3.x"))).hasMessageContaining("Section");
        assertThatThrownBy(() -> new CauseIncident("ab", true, Optional.of("3.2.1.4"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CauseIncident("ab", true, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void le_plan_ne_s_applique_qu_a_une_cause_qui_concerne_une_cle_et_pointe_sa_section() {
        assertThat(PLAN.pour(DERIVE)).isEmpty();
        ProcedureCompromission p = PLAN.pour(CLE_TSA).orElseThrow();
        assertThat(p.section()).contains("3.2");
        assertThat(p.adresse()).contains("https://exploitation.exemple/plan-compromission#procedure-3-2");
        assertThat(PLAN.pour(CLE_SANS_SECTION).orElseThrow().adresse()).as("plan entier").contains("https://exploitation.exemple/plan-compromission");
        assertThat(PLAN.pour(CLE_SANS_SECTION).orElseThrow().section()).isEmpty();
    }

    @Test
    void sans_adresse_configuree_le_plan_est_cite_par_sa_section_sans_lien() {
        PlanCompromission sansAdresse = new PlanCompromission("  ");
        assertThat(sansAdresse.adresse()).isEmpty();
        ProcedureCompromission p = sansAdresse.pour(CLE_TSA).orElseThrow();
        assertThat(p.section()).contains("3.2");
        assertThat(p.adresse()).isEmpty();
        assertThat(new PlanCompromission(" https://x.exemple/plan ").adresse()).isEqualTo("https://x.exemple/plan");
        assertThatThrownBy(() -> new PlanCompromission(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ProcedureCompromission(null, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ProcedureCompromission(Optional.empty(), null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void le_declarant_est_un_identifiant_opaque_jamais_un_courriel() {
        assertThat(new Declarant("officier-a.1").reference()).isEqualTo("personnel:officier-a.1");
        assertThatThrownBy(() -> new Declarant(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Declarant("a.tremblay@vina.ca")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Declarant("A. Tremblay")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Declarant("x".repeat(81))).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Declarant("x".repeat(80)).identifiant()).hasSize(80);
    }

    @Test
    void le_perimetre_ne_retient_que_des_codes_et_ignore_les_valeurs_vides() {
        Perimetre p = Perimetre.de("b", "signatures");
        assertThat(p.site()).contains("b");
        assertThat(p.autorite()).contains("signatures");
        assertThat(Perimetre.de(null, " ")).isEqualTo(new Perimetre(Optional.empty(), Optional.empty()));
        assertThat(Perimetre.de("", null).site()).isEmpty();
        assertThatThrownBy(() -> Perimetre.de("Site B", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Perimetre.de(null, "ac;drop")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Perimetre(null, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Perimetre(Optional.empty(), null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void le_constat_est_borne_et_refuse_un_courriel_sans_le_recopier() {
        assertThat(new DescriptionIncident("  Écart de 142 ms.\r\nSources injoignables.  ").texte()).isEqualTo("Écart de 142 ms.\nSources injoignables.");
        assertThat(new DescriptionIncident("x".repeat(DescriptionIncident.LONGUEUR_MAXIMALE)).texte()).hasSize(500);
        assertThatThrownBy(() -> new DescriptionIncident(null)).isInstanceOf(DescriptionIncident.DescriptionInvalide.class);
        assertThatThrownBy(() -> new DescriptionIncident("   ")).isInstanceOf(DescriptionIncident.DescriptionInvalide.class);
        assertThatThrownBy(() -> new DescriptionIncident("x".repeat(501))).hasMessageContaining("500");
        assertThatThrownBy(() -> new DescriptionIncident("Signalé par a.tremblay@vina.ca"))
                .isInstanceOf(DescriptionIncident.DescriptionInvalide.class).hasMessageNotContaining("tremblay");
        assertThatThrownBy(() -> new DescriptionIncident("Constat\u0007")).isInstanceOf(DescriptionIncident.DescriptionInvalide.class);
        assertThatThrownBy(() -> new DescriptionIncident("Constat\ttabulé")).isInstanceOf(DescriptionIncident.DescriptionInvalide.class);
    }

    @Test
    void un_incident_sur_une_cle_porte_la_procedure_du_plan_et_les_autres_n_en_portent_pas() {
        UUID id = UUID.randomUUID();
        Incident cle = Incident.ouvrir(id, CLE_TSA, Perimetre.de("b", null), new DescriptionIncident("Clé TSA exposée."), OUVERTURE, PLAN);
        assertThat(cle.procedure()).isPresent();
        assertThat(cle.reference()).isEqualTo("incident:" + id);
        assertThat(cle.ouverture().par().identifiant()).isEqualTo("officier-a");
        Incident derive = Incident.ouvrir(id, DERIVE, Perimetre.de("b", null), new DescriptionIncident("Dérive."), OUVERTURE, PLAN);
        assertThat(derive.procedure()).isEmpty();
        assertThatThrownBy(() -> new Incident(id, DERIVE, derive.perimetre(), derive.description(), OUVERTURE, cle.procedure()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Incident(id, CLE_TSA, cle.perimetre(), cle.description(), OUVERTURE, Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void un_incident_exige_chacune_de_ses_parties() {
        UUID id = UUID.randomUUID();
        Perimetre p = Perimetre.de(null, null);
        DescriptionIncident d = new DescriptionIncident("Constat.");
        Optional<ProcedureCompromission> aucune = Optional.empty();
        assertThatThrownBy(() -> new Incident(null, DERIVE, p, d, OUVERTURE, aucune)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Incident(id, null, p, d, OUVERTURE, aucune)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Incident(id, DERIVE, null, d, OUVERTURE, aucune)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Incident(id, DERIVE, p, null, OUVERTURE, aucune)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Incident(id, DERIVE, p, d, null, aucune)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Incident(id, DERIVE, p, d, OUVERTURE, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Incident.Ouverture(null, Instant.EPOCH)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Incident.Ouverture(new Declarant("a"), null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void les_refus_disent_la_regle_sans_recopier_la_valeur() {
        assertThat(new IncidentRefuse.HabilitationInsuffisante().getMessage()).contains("officier de sécurité");
        assertThat(new IncidentRefuse.CauseInconnue().getMessage()).contains("inconnue");
    }
}
