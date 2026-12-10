package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import ca.vinaitsolution.vinasign.enveloppe.application.FinaliserEnveloppes;
import ca.vinaitsolution.vinasign.notification.application.ExpedierCourriels;
import ca.vinaitsolution.vinasign.notification.application.ExpedierSms;
import ca.vinaitsolution.vinasign.support.CourrielDeTest;
import tools.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Notifications : courriels réellement relayés à un serveur SMTP d'essai (Mailpit), lus comme le destinataire les
 * recevrait ; SMS remis au simulateur configuré. Les sujets attendus sont rendus depuis le référentiel des modèles.
 */
public class EtapesNotification {

    @Autowired
    Api api;

    @Autowired
    EtapesSession session;

    @Autowired
    ExpedierCourriels expedition;

    @Autowired
    ExpedierSms expeditionSms;

    @Autowired
    FinaliserEnveloppes finalisation;

    private final Map<String, String> telephones = new HashMap<>();

    /** Texte d'un modèle de courriel dans une langue, variables remplacées, tel que le référentiel le publie. */
    String modele(String code, String langue, Map<String, String> variables) throws Exception {
        api.executer(get("/api/v1/referentiels/modele-courriel").param("langue", langue));
        for (JsonNode v : api.corps().get("valeurs")) {
            if (v.get("code").asString().equals(code)) {
                String texte = v.get("libelle").asString();
                for (Map.Entry<String, String> e : variables.entrySet()) {
                    texte = texte.replace("{" + e.getKey() + "}", e.getValue());
                }
                return texte;
            }
        }
        throw new AssertionError("modèle absent du référentiel : " + code);
    }

    static JsonNode recus(String courriel) throws Exception {
        return CourrielDeTest.recus(courriel);
    }

    @Etantdonné("une enveloppe envoyée par l'application d'envoi à {string} en {string} et à {string} en {string}, en parallèle")
    public void envoyeeEnLangues(String premier, String langue1, String second, String langue2) throws Exception {
        Map<String, Object> a = session.signataire(premier, 1);
        a.put("langue", session.code("langue", langue1));
        Map<String, Object> b = session.signataire(second, 1);
        b.put("langue", session.code("langue", langue2));
        session.envoyer(List.of(a, b));
    }

    @Etantdonné("une enveloppe envoyée par l'application d'envoi à {string}, joignable sur son téléphone")
    public void envoyeeAvecTelephone(String nom) throws Exception {
        String numero = "+1418555" + String.format("%04d", ThreadLocalRandom.current().nextInt(10000));
        telephones.put(nom, numero);
        Map<String, Object> s = session.signataire(nom, 1);
        s.put("telephone", numero);
        session.envoyer(List.of(s));
    }

    @Quand("la boîte d'envoi des courriels est expédiée")
    public void expedier() {
        // Toute la boîte, lot après lot : les essais précédents de la même JVM peuvent y laisser plus d'un lot devant.
        while (expedition.executer() > 0) {
            // lot suivant
        }
    }

    @Quand("la tâche de finalisation des enveloppes passe")
    public void finaliser() {
        assertThat(finalisation.executer()).isPositive();
    }

    @Alors("{string} reçoit un seul courriel, au sujet du modèle {string} dans sa langue {string}")
    public void recoitModele(String nom, String modele, String langue) throws Exception {
        JsonNode recus = recus(session.courriel(nom));
        assertThat(recus).hasSize(1);
        assertThat(recus.get(0).get("Subject").asString()).isEqualTo(modele(modele + "-sujet", langue, Map.of("reference", session.reference())));
    }

    @Alors("le courriel reçu par {string} porte son lien personnel et aucune pièce jointe")
    public void lienPersonnel(String nom) throws Exception {
        JsonNode message = CourrielDeTest.message(recus(session.courriel(nom)).get(0).get("ID").asString());
        assertThat(message.get("Text").asString()).contains("/s/" + session.lien(nom));
        assertThat(message.get("Attachments")).isEmpty();
    }

    @Alors("le corps des courriels envoyés à {string} et {string} est effacé")
    public void corpsEfface(String un, String autre) {
        assertThat(session.base().queryForObject(
                "SELECT count(*) FROM courriel_sortant WHERE destinataire IN (?, ?) AND (corps IS NOT NULL OR envoye_le IS NULL)", Integer.class,
                session.courriel(un), session.courriel(autre))).isZero();
    }

    @Alors("aucun courriel n'est parvenu à {string}")
    public void rienRecu(String nom) throws Exception {
        assertThat(recus(session.courriel(nom))).isEmpty();
    }

    @Alors("le courriel destiné à {string} est abandonné, son corps effacé")
    public void abandonne(String nom) {
        assertThat(session.base().queryForObject(
                "SELECT count(*) FROM courriel_sortant WHERE destinataire = ? AND abandonne_le IS NOT NULL AND corps IS NULL", Integer.class,
                session.courriel(nom))).isEqualTo(1);
    }

    @Alors("le téléphone de {string} n'est conservé que chiffré")
    public void telephoneChiffre(String nom) {
        assertThat(session.base().queryForObject(
                "SELECT count(*) FROM signataire WHERE id = ?::uuid AND position(convert_to(?, 'UTF8') IN telephone_chiffre) > 0", Integer.class,
                session.idSignataire(nom), telephones.get(nom).substring(1))).isZero();
    }

    @Quand("la tâche d'expédition des SMS passe")
    public void expedierSms() {
        expeditionSms.executer();
    }

    @Quand("{string} saisit le code reçu par SMS")
    public void saisitCodeSms(String nom) throws Exception {
        String texte = session.base().queryForObject("SELECT texte FROM sms_simule WHERE numero = ? ORDER BY id DESC LIMIT 1", String.class,
                telephones.get(nom));
        String code = texte.replaceAll("(?s).*?(\\d{6}).*", "$1");
        assertThat(code).hasSize(6);
        session.verifierCode(nom, code);
    }

    @Alors("aucun SMS n'est remis au numéro de {string}")
    public void aucunSms(String nom) {
        assertThat(session.base().queryForObject("SELECT count(*) FROM sms_simule WHERE numero = ?", Integer.class, telephones.get(nom))).isZero();
    }

    @Alors("aucun SMS n'est déposé pour l'organisation de l'application d'envoi")
    public void aucunSmsDepose() {
        assertThat(session.base().queryForObject("SELECT count(*) FROM sms_sortant WHERE tenant_id = ?", Integer.class,
                session.application().organisation())).isZero();
    }

    @Alors("{string} a reçu, après son invitation, le courriel du modèle {string} dans sa langue {string}")
    public void confirmationRecue(String nom, String modele, String langue) throws Exception {
        assertThat(session.base().queryForObject("SELECT count(*) FROM courriel_sortant WHERE destinataire = ? AND envoye_le IS NOT NULL",
                Integer.class, session.courriel(nom))).as("invitation et confirmation envoyées au relais").isEqualTo(2);
        JsonNode recus = recus(session.courriel(nom));
        for (int i = 0; i < 50 && recus.size() < 2; i++) {
            // Le relais d'essai indexe les messages de façon asynchrone : on attend l'arrivée du second, au plus 5 s.
            Thread.sleep(100);
            recus = recus(session.courriel(nom));
        }
        List<String> sujets = new java.util.ArrayList<>();
        recus.forEach(m -> sujets.add(m.get("Subject").asString()));
        assertThat(sujets).containsExactlyInAnyOrder(modele("invitation-sujet", langue, Map.of("reference", session.reference())),
                modele(modele + "-sujet", langue, Map.of("reference", session.reference())));
    }

    @Alors("la confirmation du modèle {string} est déposée pour {string} dans sa langue {string}")
    public void confirmationDeposee(String modele, String nom, String langue) throws Exception {
        assertThat(session.base().queryForList("SELECT sujet FROM courriel_sortant WHERE destinataire = ? AND enveloppe_id = ?::uuid "
                + "AND abandonne_le IS NULL", String.class, session.courriel(nom), session.enveloppe()))
                .contains(modele(modele + "-sujet", langue, Map.of("reference", session.reference())));
    }
}
