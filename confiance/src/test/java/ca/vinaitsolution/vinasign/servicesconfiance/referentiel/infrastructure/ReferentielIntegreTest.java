package ca.vinaitsolution.vinasign.servicesconfiance.referentiel.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

/**
 * Référentiels de la console d'exploitation par le connecteur interne, sur la base réelle : valeurs actives triées par
 * ordre, libellés fr/en, attributs typés ; une valeur ajoutée ou désactivée en base vaut sans redéploiement.
 */
class ReferentielIntegreTest extends ServiceEssai {

    private static final String RACINE = "/interne/v1/referentiels/";

    @Autowired
    JdbcTemplate jdbc;

    private EnregistrementDEssai http;

    @BeforeEach
    void preparer() throws Exception {
        http = new EnregistrementDEssai(portInterne);
    }

    private static JsonNode valeur(Reponse r, String code) {
        for (JsonNode v : r.corps()) {
            if (code.equals(v.path("code").asString())) {
                return v;
            }
        }
        return null;
    }

    private static List<String> codes(Reponse r) {
        List<String> codes = new ArrayList<>();
        r.corps().forEach(v -> codes.add(v.path("code").asString()));
        return codes;
    }

    @Test
    void les_etats_du_service_de_confiance_portent_leurs_libelles_et_leur_tonalite() throws Exception {
        Reponse r = http.lire(RACINE + "etat-service-confiance");
        assertThat(r.statut()).isEqualTo(200);
        assertThat(codes(r)).contains("emet", "refuse", "inconnu", "en-service", "hors-ligne", "retenue", "candidate", "injoignable",
                "ecartee", "sain", "alerte", "valide", "revoque", "suspendu", "expire");
        assertThat(codes(r).indexOf("emet")).as("trié par ordre").isLessThan(codes(r).indexOf("refuse"));
        JsonNode emet = valeur(r, "emet");
        assertThat(emet.path("libelles").path("fr").asString()).isEqualTo("Émet des jetons");
        assertThat(emet.path("libelles").path("en").asString()).isEqualTo("Issuing tokens");
        assertThat(emet.path("attributs").path("tonalite").asString()).isEqualTo("succes");
    }

    @Test
    void les_motifs_de_revocation_portent_code_crl_exigence_de_date_et_description() throws Exception {
        Reponse r = http.lire(RACINE + "motif-revocation");
        JsonNode cle = valeur(r, "compromission-cle");
        assertThat(cle.path("attributs").path("codeCrl").isInt()).isTrue();
        assertThat(cle.path("attributs").path("codeCrl").asInt()).isEqualTo(1);
        assertThat(cle.path("attributs").path("exigeDateCompromission").isBoolean()).isTrue();
        assertThat(cle.path("attributs").path("exigeDateCompromission").asBoolean()).isTrue();
        assertThat(cle.path("attributs").path("descriptionFr").asString()).isEqualTo("La clé privée est, ou pourrait être, connue d'un tiers.");
        assertThat(cle.path("attributs").path("descriptionEn").asString()).isNotBlank();
        assertThat(valeur(r, "compromission-ac").path("attributs").path("exigeDateCompromission").asBoolean()).isTrue();
        assertThat(valeur(r, "remplace").path("attributs").path("exigeDateCompromission").asBoolean()).isFalse();
    }

    @Test
    void une_valeur_desactivee_disparait_et_une_valeur_ajoutee_parait_sans_redeploiement() throws Exception {
        jdbc.update("insert into type_operation_confiance (code, libelle_fr, libelle_en, ordre) values ('essai-referentiel', 'Essai', 'Test', 995) "
                + "on conflict do nothing");
        assertThat(codes(http.lire(RACINE + "type-operation-confiance"))).contains("essai-referentiel", "certificat-emis");
        jdbc.update("update motif_revocation_certificat set actif = false where code = 'privilege-retire'");
        try {
            assertThat(codes(http.lire(RACINE + "motif-revocation"))).doesNotContain("privilege-retire").contains("remplace");
        } finally {
            jdbc.update("update motif_revocation_certificat set actif = true where code = 'privilege-retire'");
        }
    }

    @Test
    void un_type_inconnu_rend_404_avec_un_code_stable() throws Exception {
        Reponse r = http.lire(RACINE + "inexistant");
        assertThat(r.statut()).isEqualTo(404);
        assertThat(r.texte("code")).isEqualTo("introuvable");
        assertThat(r.texte("erreur")).doesNotContain("inexistant");
    }
}
