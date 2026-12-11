package ca.vinaitsolution.vinasign.servicesconfiance.incident.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/**
 * VS-155, VS-206 sur le service complet et la base réelle : l'officier de sécurité ouvre un incident par le connecteur
 * interne ; il est consigné au journal chaîné sans son constat, inscrit avec la procédure du plan de compromission si la
 * cause est une clé, et listé parmi les incidents ouverts. Toute autre personne est refusée.
 */
class IncidentIntegreTest extends ServiceEssai {

    private static final String INCIDENTS = "/interne/v1/incidents";

    @Autowired JdbcTemplate jdbc;

    private EnregistrementDEssai http;
    private final String suffixe = UUID.randomUUID().toString().substring(0, 8);
    private final String officier = "officier-i-" + suffixe;
    private final String auditeur = "auditeur-i-" + suffixe;

    @BeforeEach
    void preparer() throws Exception {
        http = new EnregistrementDEssai(portInterne);
        jdbc.update("insert into habilitation_operateur (operateur, role) values (?, 'officier-securite'), (?, 'auditeur')", officier, auditeur);
    }

    private Reponse ouvrir(String cause, String site, String autorite, String description, String declarant) throws Exception {
        Map<String, Object> corps = new HashMap<>();
        corps.put("cause", cause);
        corps.put("site", site);
        corps.put("autorite", autorite);
        corps.put("description", description);
        corps.put("declarant", declarant);
        return http.poster(INCIDENTS, corps);
    }

    private Map<String, Object> journal(String objet) {
        return jdbc.queryForMap("select operation, acteur, details from journal_operation where objet = ?", objet);
    }

    @Test
    void un_incident_sur_une_cle_est_consigne_sans_constat_et_indique_la_procedure_du_plan() throws Exception {
        Reponse r = ouvrir("cle-unite-horodatage", "b", "tsa-b", "Clé de l'unité TSA du site B exposée lors d'une maintenance.", officier);
        assertThat(r.statut()).isEqualTo(201);
        JsonNode v = r.corps();
        String id = v.path("id").asString();
        assertThat(v.path("cause").asString()).isEqualTo("cle-unite-horodatage");
        assertThat(v.path("concerneUneCle").asBoolean()).isTrue();
        assertThat(v.path("site").asString()).isEqualTo("b");
        assertThat(v.path("autorite").asString()).isEqualTo("tsa-b");
        assertThat(v.path("declarant").asString()).isEqualTo(officier);
        assertThat(v.path("procedure").path("section").asString()).isEqualTo("3.2");
        assertThat(v.path("procedure").path("adresse").asString()).isEqualTo(PLAN_COMPROMISSION + "#procedure-3-2");

        Map<String, Object> entree = journal("incident:" + id);
        assertThat(entree.get("operation")).isEqualTo("incident-ouvert");
        assertThat(entree.get("acteur")).isEqualTo("personnel:" + officier);
        assertThat((String) entree.get("details")).isEqualTo("autorite=tsa-b;cause=cle-unite-horodatage;procedure=3.2;site=b")
                .doesNotContain("maintenance");

        JsonNode ouvert = trouver(http.lire(INCIDENTS).corps(), id);
        assertThat(ouvert.path("description").asString()).isEqualTo("Clé de l'unité TSA du site B exposée lors d'une maintenance.");
        assertThat(ouvert.path("procedure").path("adresse").asString()).isEqualTo(PLAN_COMPROMISSION + "#procedure-3-2");
        assertThat(ouvert.path("ouvertLe").asString()).isNotBlank();
    }

    @Test
    void un_incident_general_sans_cle_n_indique_aucune_procedure() throws Exception {
        Reponse r = ouvrir("journal-rompu", null, "", "Rupture relevée à l'entrée 18410.", officier);
        assertThat(r.statut()).isEqualTo(201);
        String id = r.corps().path("id").asString();
        assertThat(r.corps().path("procedure").isMissingNode() || r.corps().path("procedure").isNull()).isTrue();
        assertThat(journal("incident:" + id).get("details")).isEqualTo("cause=journal-rompu");
        JsonNode lu = trouver(http.lire(INCIDENTS).corps(), id);
        assertThat(lu.path("concerneUneCle").asBoolean()).isFalse();
        assertThat(lu.path("site").isMissingNode() || lu.path("site").isNull()).isTrue();
    }

    @Test
    void une_cause_sur_une_cle_sans_section_renvoie_au_plan_entier() throws Exception {
        String cause = "essai-cle-" + suffixe;
        jdbc.update("insert into cause_incident_confiance (code, libelle_fr, libelle_en, description_fr, description_en, concerne_cle, ordre) "
                + "values (?, 'Essai', 'Test', 'Essai', 'Test', true, 995)", cause);
        Reponse r = ouvrir(cause, "a", null, "Soupçon sur une clé.", officier);
        assertThat(r.statut()).isEqualTo(201);
        assertThat(r.corps().path("procedure").path("adresse").asString()).isEqualTo(PLAN_COMPROMISSION);
        assertThat(journal("incident:" + r.corps().path("id").asString()).get("details")).isEqualTo("cause=" + cause + ";procedure=plan;site=a");
        JsonNode lu = trouver(http.lire(INCIDENTS).corps(), r.corps().path("id").asString());
        assertThat(lu.path("procedure").path("adresse").asString()).isEqualTo(PLAN_COMPROMISSION);
        assertThat(lu.path("procedure").path("section").isMissingNode() || lu.path("procedure").path("section").isNull()).isTrue();
    }

    @Test
    void refus_par_defaut_un_auditeur_ou_un_inconnu_n_ouvre_pas_d_incident() throws Exception {
        long avant = jdbc.queryForObject("select count(*) from incident_confiance", Long.class);
        for (String personne : List.of(auditeur, "inconnu-" + suffixe)) {
            Reponse r = ouvrir("derive-horloge", "b", null, "Dérive.", personne);
            assertThat(r.statut()).isEqualTo(403);
            assertThat(r.texte("code")).isEqualTo("habilitation-insuffisante");
        }
        assertThat(jdbc.queryForObject("select count(*) from incident_confiance", Long.class)).isEqualTo(avant);
    }

    @Test
    void cause_inconnue_constat_avec_courriel_ou_corps_mal_forme_rendent_400_sans_recopie() throws Exception {
        Reponse inconnue = ouvrir("cause-inventee", null, null, "Constat.", officier);
        assertThat(inconnue.statut()).isEqualTo(400);
        assertThat(inconnue.texte("code")).isEqualTo("parametres-invalides");
        assertThat(inconnue.texte("erreur")).doesNotContain("cause-inventee");
        Reponse courriel = ouvrir("derive-horloge", null, null, "Prévenir m.roy@vina.ca", officier);
        assertThat(courriel.statut()).isEqualTo(400);
        assertThat(courriel.texte("erreur")).doesNotContain("m.roy");
        Reponse cause = ouvrir("derive-horloge", "Site B", null, "Constat.", officier);
        assertThat(cause.statut()).isEqualTo(400);
        Reponse malForme = http.poster(INCIDENTS, "pas un objet");
        assertThat(malForme.statut()).isEqualTo(400);
        assertThat(malForme.texte("erreur")).contains("corps mal formé");
    }

    @Test
    void une_cause_desactivee_au_referentiel_ne_s_ouvre_plus() throws Exception {
        jdbc.update("update cause_incident_confiance set actif = false where code = 'site-indisponible'");
        try {
            assertThat(ouvrir("site-indisponible", "b", null, "Site muet.", officier).statut()).isEqualTo(400);
        } finally {
            jdbc.update("update cause_incident_confiance set actif = true where code = 'site-indisponible'");
        }
    }

    @Test
    void le_referentiel_des_causes_dit_lesquelles_concernent_une_cle_et_leur_section() throws Exception {
        Reponse r = http.lire("/interne/v1/referentiels/cause-incident-confiance");
        assertThat(r.statut()).isEqualTo(200);
        JsonNode tsa = trouverCode(r.corps(), "cle-unite-horodatage");
        assertThat(tsa.path("attributs").path("concerneUneCle").asBoolean()).isTrue();
        assertThat(tsa.path("attributs").path("procedure").asString()).isEqualTo("3.2");
        assertThat(tsa.path("attributs").path("descriptionFr").asString()).isNotBlank();
        assertThat(tsa.path("attributs").path("descriptionEn").asString()).isNotBlank();
        assertThat(tsa.path("libelles").path("en").asString()).isEqualTo("Timestamping unit key");
        JsonNode derive = trouverCode(r.corps(), "derive-horloge");
        assertThat(derive.path("attributs").path("concerneUneCle").isBoolean()).isTrue();
        assertThat(derive.path("attributs").path("concerneUneCle").asBoolean()).isFalse();
        assertThat(derive.path("attributs").path("procedure").isString()).isTrue();
        assertThat(derive.path("attributs").path("procedure").asString()).isEmpty();
    }

    private static JsonNode trouver(JsonNode liste, String id) {
        for (JsonNode i : liste) {
            if (id.equals(i.path("id").asString())) {
                return i;
            }
        }
        throw new AssertionError("Incident absent de la liste des incidents ouverts : " + id);
    }

    private static JsonNode trouverCode(JsonNode liste, String code) {
        for (JsonNode v : liste) {
            if (code.equals(v.path("code").asString())) {
                return v;
            }
        }
        throw new AssertionError("Valeur absente : " + code);
    }
}
