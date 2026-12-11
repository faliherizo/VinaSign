package ca.vinaitsolution.vinasign.confiance.infrastructure.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ca.vinaitsolution.vinasign.confiance.application.exploitation.FiltreJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OperationControlee;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OuvertureIncident;
import ca.vinaitsolution.vinasign.confiance.domain.OperationConfianceRefusee;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** VS-ADR-016 — relais de la console vers le connecteur interne des services de confiance : contrat et refus traduits. */
class ConsoleConfianceHttpTest {

    private static final String BASE = "https://confiance/interne/v1";
    private static final UUID ID = UUID.fromString("7d1c3c2e-6a1b-4f0e-9a51-1f2b3c4d5e6f");
    private static final String VUE = """
            {"id":"7d1c3c2e-6a1b-4f0e-9a51-1f2b3c4d5e6f","nature":"revocation-certificat","objet":"certificat:signatures.4f2a",
             "parametres":{"autorite":"signatures","numero":"4f2a","motif":"remplace"},"etat":"proposee","proposeur":"officier-a",
             "proposeeLe":"2027-03-10T09:31:00Z","expireLe":"2027-03-11T09:31:00Z","decideur":null,"decideeLe":null}""";

    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://confiance");
    private final MockRestServiceServer serveur = MockRestServiceServer.bindTo(builder).build();
    private final ConsoleConfianceHttp http = new ConsoleConfianceHttp(builder.build());

    @Test
    void le_registre_est_interroge_par_numero_et_un_numero_inconnu_rend_une_liste_vide() {
        serveur.expect(requestTo(BASE + "/certificats/4f2a")).andExpect(method(HttpMethod.GET)).andRespond(withSuccess("""
                [{"autorite":"signatures","numero":"4f2a","profil":"cachet-organisation","debut":"2027-03-02T00:00:00Z",
                  "fin":"2030-03-02T00:00:00Z","etat":"valide","revoqueLe":null,"motif":null,"titulaire":"CN=Clinique"}]""",
                MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/certificats/ff")).andRespond(withStatus(HttpStatus.NOT_FOUND)
                .contentType(MediaType.APPLICATION_JSON).body("{\"code\":\"introuvable\",\"erreur\":\"x\"}"));
        serveur.expect(requestTo(BASE + "/certificats/ee")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        serveur.expect(requestTo(BASE + "/certificats/dd")).andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        assertThat(http.rechercher("4f2a")).singleElement().satisfies(c -> {
            assertThat(c.titulaire()).isEqualTo("CN=Clinique");
            assertThat(c.fin()).isEqualTo(Instant.parse("2030-03-02T00:00:00Z"));
        });
        assertThat(http.rechercher("ff")).isEmpty();
        assertThat(http.rechercher("ee")).isEmpty();
        assertThat(http.rechercher("dd")).isEmpty();
        serveur.verify();
    }

    @Test
    void un_autre_refus_du_registre_n_est_pas_masque_en_liste_vide() {
        serveur.expect(requestTo(BASE + "/certificats/4f2a")).andRespond(withStatus(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON).body("{\"code\":\"habilitation-insuffisante\"}"));
        assertThat(assertThrows(OperationConfianceRefusee.class, () -> http.rechercher("4f2a")).type()).isEqualTo("habilitation-insuffisante");
    }

    @Test
    void la_proposition_et_les_decisions_transmettent_la_personne_sous_son_identifiant() {
        serveur.expect(requestTo(BASE + "/controle/operations")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"nature\":\"revocation-certificat\",\"parametres\":{\"numero\":\"4f2a\"},\"proposeur\":\"officier-a\"}",
                        JsonCompareMode.STRICT))
                .andRespond(withSuccess(VUE, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/controle/operations/" + ID + "/approbation")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"decideur\":\"officier-b\"}", JsonCompareMode.STRICT)).andRespond(withSuccess(VUE, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/controle/operations/" + ID + "/rejet")).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(VUE, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/controle/operations/" + ID)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(VUE, MediaType.APPLICATION_JSON));

        OperationControlee proposee = http.proposer("revocation-certificat", Map.of("numero", "4f2a"), "officier-a");
        assertThat(proposee.parametres()).containsEntry("motif", "remplace");
        assertThat(proposee.expireLe()).isEqualTo(Instant.parse("2027-03-11T09:31:00Z"));
        assertThat(http.approuver(ID, "officier-b").id()).isEqualTo(ID);
        assertThat(http.rejeter(ID, "officier-b").etat()).isEqualTo("proposee");
        assertThat(http.consulter(ID).proposeur()).isEqualTo("officier-a");
        serveur.verify();
    }

    @Test
    void les_operations_en_attente_sont_demandees_par_etat_et_nature() {
        serveur.expect(requestTo(BASE + "/controle/operations?etat=proposee&nature=revocation-certificat"))
                .andRespond(withSuccess("[" + VUE + "]", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/controle/operations?etat=proposee&nature=revocation-certificat")).andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        assertThat(http.enAttente("revocation-certificat")).hasSize(1);
        assertThat(http.enAttente("revocation-certificat")).isEmpty();
    }

    @ParameterizedTest(name = "{0} {1} → {2}")
    @CsvSource({"FORBIDDEN, meme-personne, meme-personne", "FORBIDDEN, habilitation-insuffisante, habilitation-insuffisante",
            "CONFLICT, deja-decidee, operation-deja-decidee", "UNPROCESSABLE_CONTENT, revocation-refusee, revocation-refusee",
            "NOT_FOUND, introuvable, confiance-introuvable", "BAD_REQUEST, parametres-invalides, parametres-confiance-invalides"})
    void chaque_refus_du_controle_devient_une_erreur_metier_d_apres_son_code(HttpStatus statut, String code, String type) {
        serveur.expect(requestTo(BASE + "/controle/operations/" + ID + "/approbation")).andRespond(withStatus(statut)
                .contentType(MediaType.APPLICATION_JSON).body("{\"erreur\":\"détail interne\",\"code\":\"" + code + "\"}"));
        assertThat(assertThrows(OperationConfianceRefusee.class, () -> http.approuver(ID, "officier-b")).type()).isEqualTo(type);
    }

    @Test
    void un_refus_sans_code_est_introuvable_en_404_et_une_erreur_de_raccordement_sinon() {
        serveur.expect(requestTo(BASE + "/controle/operations/" + ID)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        serveur.expect(requestTo(BASE + "/controle/operations/" + ID)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThat(assertThrows(OperationConfianceRefusee.class, () -> http.consulter(ID)).type()).isEqualTo("confiance-introuvable");
        assertThrows(IllegalStateException.class, () -> http.consulter(ID));
    }

    @Test
    void une_vue_incomplete_est_refusee() {
        serveur.expect(requestTo(BASE + "/controle/operations/" + ID)).andRespond(withSuccess("{\"id\":\"" + ID + "\"}", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/controle/operations/" + ID)).andRespond(withSuccess("{\"etat\":\"proposee\"}", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/controle/operations/" + ID)).andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        assertThrows(IllegalStateException.class, () -> http.consulter(ID));
        assertThrows(IllegalStateException.class, () -> http.consulter(ID));
        assertThrows(IllegalStateException.class, () -> http.consulter(ID));
    }

    @Test
    void le_journal_est_lu_filtre_verifie_et_exporte_tel_quel() {
        serveur.expect(requestTo(BASE + "/journal/entrees?limite=20&operation=crl-publiee&du=2027-03-01&au=2027-03-10&avant=42"))
                .andRespond(withSuccess("""
                        {"entrees":[{"rang":41,"instant":"2027-03-01T08:00:00Z","operation":"crl-publiee","acteur":"systeme",
                          "objet":"signatures.1280","details":{"numero":"1280"},"precedente":"aa","empreinte":"bb"}],"suivant":41}""",
                        MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/journal/entrees?limite=50")).andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/journal/verification")).andRespond(withSuccess(
                "{\"integre\":true,\"entrees\":18412,\"rupture\":null,\"tete\":\"cc\",\"dernierAncrage\":null}", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/journal?depuis=1&limite=1000")).andRespond(withSuccess("{\"format\":\"f\"}", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/journal?depuis=2&limite=10")).andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        var page = http.entrees(new FiltreJournal("crl-publiee", LocalDate.of(2027, 3, 1), LocalDate.of(2027, 3, 10), 42L, 20));
        assertThat(page.suivant()).isEqualTo(41L);
        assertThat(page.entrees()).singleElement().satisfies(e -> assertThat(e.details()).containsEntry("numero", "1280"));
        assertThat(http.entrees(new FiltreJournal(null, null, null, null, 50)).entrees()).isEmpty();
        assertThat(http.verification().entrees()).isEqualTo(18412L);
        assertThat(new String(http.exporter(1, 1000), StandardCharsets.UTF_8)).isEqualTo("{\"format\":\"f\"}");
        assertThat(http.exporter(2, 10)).isEmpty();
        serveur.verify();
    }

    @Test
    void une_verification_sans_reponse_est_une_erreur() {
        serveur.expect(requestTo(BASE + "/journal/verification")).andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        assertThrows(NullPointerException.class, http::verification);
    }

    @Test
    void un_export_signe_impossible_faute_d_horodatage_devient_un_conflit_metier() {
        serveur.expect(requestTo(BASE + "/journal?depuis=1&limite=1000")).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_JSON).body("{\"erreur\":\"détail interne\",\"code\":\"horodatage-indisponible\"}"));
        serveur.expect(requestTo(BASE + "/journal?depuis=1&limite=1000")).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        OperationConfianceRefusee refus = assertThrows(OperationConfianceRefusee.class, () -> http.exporter(1, 1000));
        assertThat(refus.type()).isEqualTo("horodatage-indisponible");
        assertThat(refus.getMessage()).doesNotContain("détail interne");
        assertThrows(RuntimeException.class, () -> http.exporter(1, 1000));
    }

    @Test
    void l_export_depose_est_transmis_tel_quel_et_le_verdict_relu() {
        serveur.expect(requestTo(BASE + "/journal/export/verification")).andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON)).andExpect(content().string("{\"format\":\"x\"}"))
                .andRespond(withSuccess("""
                        {"format":"vinasign-journal-confiance/2","verdict":"jeton-invalide","entrees":2,"premierRang":1,"dernierRang":2,
                         "rupture":null,"rangJetonInvalide":2,"scelle":true,"sceau":{"valide":true,"instant":"2027-03-10T05:00:00Z","motif":null},
                         "ancrages":[{"rang":2,"valide":false,"instant":null,"motif":"empreinte-differente"}]}""", MediaType.APPLICATION_JSON));
        var verdict = http.verifierExport("{\"format\":\"x\"}".getBytes(StandardCharsets.UTF_8));
        assertThat(verdict.verdict()).isEqualTo("jeton-invalide");
        assertThat(verdict.rangJetonInvalide()).isEqualTo(2L);
        assertThat(verdict.sceau().instant()).isEqualTo(Instant.parse("2027-03-10T05:00:00Z"));
        assertThat(verdict.ancrages()).singleElement().satisfies(a -> assertThat(a.motif()).isEqualTo("empreinte-differente"));
        serveur.verify();
    }

    @ParameterizedTest(name = "{0} {1} → {2}")
    @CsvSource({"BAD_REQUEST, export-illisible, export-journal-illisible", "PAYLOAD_TOO_LARGE, export-trop-volumineux, export-journal-trop-volumineux"})
    void un_export_refuse_par_les_services_devient_une_erreur_metier_sans_recopier_leur_reponse(HttpStatus statut, String code, String type) {
        serveur.expect(requestTo(BASE + "/journal/export/verification")).andRespond(withStatus(statut)
                .contentType(MediaType.APPLICATION_JSON).body("{\"erreur\":\"détail interne\",\"code\":\"" + code + "\"}"));
        OperationConfianceRefusee refus = assertThrows(OperationConfianceRefusee.class, () -> http.verifierExport(new byte[] {'{', '}'}));
        assertThat(refus.type()).isEqualTo(type);
        assertThat(refus.getMessage()).doesNotContain("détail interne");
    }

    @Test
    void une_verification_d_export_sans_reponse_est_une_erreur() {
        serveur.expect(requestTo(BASE + "/journal/export/verification")).andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        assertThrows(NullPointerException.class, () -> http.verifierExport(new byte[] {'{', '}'}));
    }

    private static final String INCIDENT = """
            {"id":"7d1c3c2e-6a1b-4f0e-9a51-1f2b3c4d5e6f","cause":"cle-unite-horodatage","concerneUneCle":true,"site":"principal",
             "autorite":"horodatage","description":"Accès anormal","declarant":"officier-a","ouvertLe":"2027-03-10T09:31:00Z",
             "procedure":{"section":"3.2","adresse":"https://exploitation.exemple/plan#procedure-3-2"}}""";

    @Test
    void l_ouverture_d_incident_transmet_le_declarant_et_rend_la_procedure() {
        serveur.expect(requestTo(BASE + "/incidents")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"cause":"cle-unite-horodatage","site":"principal","autorite":"horodatage","description":"Accès anormal",
                         "declarant":"officier-a"}""", JsonCompareMode.STRICT))
                .andRespond(withSuccess(INCIDENT, MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/incidents")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[" + INCIDENT + "]", MediaType.APPLICATION_JSON));

        assertThat(http.ouvrir(new OuvertureIncident("cle-unite-horodatage", "principal", "horodatage", "Accès anormal"), "officier-a"))
                .satisfies(i -> {
                    assertThat(i.id()).isEqualTo(ID);
                    assertThat(i.procedure().section()).isEqualTo("3.2");
                });
        assertThat(http.ouverts()).singleElement().satisfies(i -> assertThat(i.declarant()).isEqualTo("officier-a"));
        serveur.verify();
    }

    @Test
    void une_ouverture_sans_identifiant_ou_refusee_est_une_erreur() {
        OuvertureIncident ouverture = new OuvertureIncident("autre", null, null, "x");
        serveur.expect(requestTo(BASE + "/incidents")).andRespond(withSuccess("{\"concerneUneCle\":false}", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/incidents")).andRespond(withSuccess("", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo(BASE + "/incidents")).andRespond(withStatus(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON).body("{\"code\":\"habilitation-insuffisante\",\"erreur\":\"détail interne\"}"));
        assertThrows(IllegalStateException.class, () -> http.ouvrir(ouverture, "officier-a"));
        assertThrows(IllegalStateException.class, () -> http.ouvrir(ouverture, "officier-a"));
        OperationConfianceRefusee refus = assertThrows(OperationConfianceRefusee.class, () -> http.ouvrir(ouverture, "officier-a"));
        assertThat(refus.type()).isEqualTo("habilitation-insuffisante");
        assertThat(refus.getMessage()).doesNotContain("détail interne");
    }

    @Test
    void les_referentiels_portent_libelles_et_attributs() {
        serveur.expect(requestTo(BASE + "/referentiels/motif-revocation")).andRespond(withSuccess("""
                [{"code":"compromission-cle","libelles":{"fr":"Compromission de la clé","en":"Key compromise"},
                  "attributs":{"codeCrl":1,"exigeDateCompromission":true}}]""", MediaType.APPLICATION_JSON));
        assertThat(http.valeurs("motif-revocation")).singleElement().satisfies(v -> {
            assertThat(v.libelles()).containsEntry("en", "Key compromise");
            assertThat(v.attributs()).containsEntry("exigeDateCompromission", true);
        });
    }
}
