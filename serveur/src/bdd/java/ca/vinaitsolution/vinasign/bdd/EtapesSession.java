package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ca.vinaitsolution.vinasign.acces.infrastructure.securite.JetonsProprietes;
import ca.vinaitsolution.vinasign.session.application.RelancerSignataires;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest.Application;
import ca.vinaitsolution.vinasign.support.InvitationsCapturees;
import tools.jackson.databind.JsonNode;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseDataSource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Parcours du signataire (contexte session) et socle partagé par les autres contextes : application d'envoi d'une
 * organisation désignée par un nom de scénario, enveloppe envoyée, liens reçus et sessions ouvertes par chaque signataire.
 * Les codes de référentiel sont découverts par l'API ; organisations, courriels et jetons sont générés.
 */
public class EtapesSession {

    static final String SESSION = "X-Session-Signataire";

    @Autowired
    Api api;

    @Autowired
    tools.jackson.databind.ObjectMapper json;

    @Autowired
    org.springframework.test.web.servlet.MockMvc mvc;

    @Autowired
    ApplicationsDeTest applications;

    @Autowired
    InvitationsCapturees invitations;

    @Autowired
    RelancerSignataires relances;

    @Autowired
    JetonsProprietes jetons;

    @Autowired
    @LiquibaseDataSource
    DataSource proprietaire;

    @Value("${vinasign.session.frequence-relance}")
    Duration frequenceRelance;

    @Value("${vinasign.session.relances-max}")
    int relancesMax;

    @Value("${vinasign.session.duree-integree}")
    Duration dureeIntegree;

    private final Map<String, UUID> organisations = new HashMap<>();
    private Application app;
    private String enveloppe;
    private String reference;
    private final Map<String, String> signataires = new LinkedHashMap<>();
    private final Map<String, String> courriels = new HashMap<>();
    private final Map<String, String> sujets = new HashMap<>();
    private final Map<String, JsonNode> vues = new HashMap<>();
    private final Map<String, String> liensPrecedents = new HashMap<>();
    private int invitationsAvant;
    private String lienIntegre;
    private Instant demandeIntegree;

    // ---- Socle partagé ----

    JdbcTemplate base() {
        return new JdbcTemplate(proprietaire);
    }

    Application application() {
        return app;
    }

    String enveloppe() {
        return enveloppe;
    }

    String reference() {
        return reference;
    }

    String courriel(String nom) {
        return courriels.get(nom);
    }

    String idSignataire(String nom) {
        return signataires.get(nom);
    }

    JsonNode vue(String nom) {
        return vues.get(nom);
    }

    String jetonSession(String nom) {
        return vues.get(nom).get("jetonSession").asString();
    }

    UUID organisation(String nom) {
        return organisations.computeIfAbsent(nom, n -> UUID.randomUUID());
    }

    /** Valeurs actives d'un référentiel, telles que l'API les publie. */
    List<JsonNode> valeurs(String referentiel) throws Exception {
        MockHttpServletResponse r = mvc.perform(get("/api/v1/referentiels/" + referentiel)).andReturn().getResponse();
        assertThat(r.getStatus()).as(referentiel).isEqualTo(200);
        List<JsonNode> valeurs = new ArrayList<>();
        json.readTree(r.getContentAsString(StandardCharsets.UTF_8)).get("valeurs").forEach(valeurs::add);
        return valeurs;
    }

    /** Le code exige d'exister au référentiel : aucune valeur n'est supposée sans que l'API la publie. */
    String code(String referentiel, String code) throws Exception {
        assertThat(valeurs(referentiel)).as(referentiel + " publie " + code).anyMatch(v -> v.get("code").asString().equals(code));
        return code;
    }

    String codeOu(String referentiel, Predicate<JsonNode> critere) throws Exception {
        return valeurs(referentiel).stream().filter(critere).findFirst().orElseThrow().get("code").asString();
    }

    List<String> portees() throws Exception {
        return valeurs("portee-api").stream().map(v -> v.get("code").asString()).toList();
    }

    JwtRequestPostProcessor jetonApplication(Application a, List<String> portees) {
        return jwt().jwt(j -> j.subject(a.clientId()).claim("org", a.organisation().toString()).claim("client_id", a.clientId()))
                .authorities(portees.stream().<GrantedAuthority>map(p -> new SimpleGrantedAuthority("SCOPE_" + p)).toList());
    }

    /** Jeton de l'application d'envoi, portant toutes les portées publiées. */
    JwtRequestPostProcessor jetonApplication() throws Exception {
        return jetonApplication(app, portees());
    }

    MockHttpServletResponse appel(MockHttpServletRequestBuilder requete, Object corps) throws Exception {
        MockHttpServletRequestBuilder r = requete.with(jetonApplication()).header("Idempotency-Key", UUID.randomUUID().toString());
        if (corps != null) {
            r = r.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps));
        }
        return api.executer(r);
    }

    Application nouvelleApplication(String organisation) throws Exception {
        return applications.enregistrer(organisation(organisation), portees().toArray(String[]::new));
    }

    Map<String, Object> signataire(String nom, int ordre) throws Exception {
        return signataire(nom, ordre, nom.toLowerCase(Locale.ROOT).replace(' ', '-') + "-" + UUID.randomUUID() + "@exemple.ca");
    }

    Map<String, Object> signataire(String nom, int ordre, String courriel) throws Exception {
        courriels.put(nom, courriel);
        Map<String, Object> s = new HashMap<>(Map.of("nom", nom, "courriel", courriel, "langue", code("langue", "fr"),
                "type", code("type-signataire", "invite"), "ordre", ordre));
        return s;
    }

    /** Enveloppe en mode empreinte (aucun document chez VinaSign), signataires définis, envoyée. */
    void envoyer(List<Map<String, Object>> liste) throws Exception {
        reference = "BDD-" + UUID.randomUUID();
        MockHttpServletResponse creee = appel(post("/api/v1/envelopes"), Map.of("externalReference", reference,
                "mode", code("mode-enveloppe", "empreinte"), "expiresAt", Instant.now().plusSeconds(86400).toString()));
        assertThat(creee.getStatus()).as(creee.getContentAsString()).isEqualTo(201);
        enveloppe = api.corps().get("id").asString();
        MockHttpServletResponse definis = appel(put("/api/v1/envelopes/" + enveloppe + "/signers"), liste);
        assertThat(definis.getStatus()).as(definis.getContentAsString()).isEqualTo(200);
        signataires.clear();
        for (JsonNode s : api.corps().get("signataires")) {
            signataires.put(s.get("nom").asString(), s.get("id").asString());
        }
        MockHttpServletResponse envoyee = appel(post("/api/v1/envelopes/" + enveloppe + "/send"), null);
        assertThat(envoyee.getStatus()).as(envoyee.getContentAsString()).isEqualTo(200);
    }

    List<Map<String, String>> invitationsDe(String nom) {
        return invitations.pour(enveloppe).stream().filter(a -> signataires.get(nom).equals(a.get("signataire"))).toList();
    }

    /** Dernier lien émis pour ce signataire. */
    String lien(String nom) {
        List<Map<String, String>> recues = invitationsDe(nom);
        assertThat(recues).as("lien de " + nom).isNotEmpty();
        return recues.get(recues.size() - 1).get("jeton");
    }

    MockHttpServletResponse ouvrirLien(String jeton) throws Exception {
        return api.executer(post("/api/v1/signataire/ouverture").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("jeton", jeton))));
    }

    MockHttpServletResponse depuisSession(String nom, MockHttpServletRequestBuilder requete, Object corps) throws Exception {
        MockHttpServletRequestBuilder r = requete.header(SESSION, jetonSession(nom));
        if (corps != null) {
            r = r.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps));
        }
        return api.executer(r);
    }

    static String sha256(String texte) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texte.getBytes(StandardCharsets.UTF_8)));
    }

    // ---- Mise en place ----

    @Etantdonné("l'application d'envoi de {string}")
    public void applicationEnvoi(String organisation) throws Exception {
        app = nouvelleApplication(organisation);
    }

    @Etantdonné("une enveloppe envoyée par l'application d'envoi à {string} puis {string}, dans cet ordre")
    public void envoyeeDansOrdre(String premier, String second) throws Exception {
        envoyer(List.of(signataire(premier, 1), signataire(second, 2)));
    }

    @Etantdonné("une enveloppe envoyée par l'application d'envoi à {string} et {string}, en parallèle")
    public void envoyeeEnParallele(String premier, String second) throws Exception {
        envoyer(List.of(signataire(premier, 1), signataire(second, 1)));
    }

    @Etantdonné("une enveloppe envoyée par l'application d'envoi à {string}")
    public void envoyeeA(String nom) throws Exception {
        envoyer(List.of(signataire(nom, 1)));
    }

    @Etantdonné("une enveloppe envoyée par l'application d'envoi à {string} au niveau d'authentification {string}")
    public void envoyeeAuNiveau(String nom, String niveau) throws Exception {
        Map<String, Object> s = signataire(nom, 1);
        s.put("niveau", code("niveau-authentification", niveau));
        envoyer(List.of(s));
    }

    @Etantdonné("une enveloppe envoyée par l'application d'envoi à son utilisateur {string}")
    public void envoyeeAUtilisateur(String nom) throws Exception {
        String sujet = "utilisateur-" + UUID.randomUUID();
        sujets.put(nom, sujet);
        envoyer(List.of(Map.of("nom", nom, "langue", code("langue", "fr"), "type", code("type-signataire", "utilisateur-application"),
                "ordre", 1, "sujetExterne", sujet)));
    }

    // ---- Liens et ouverture ----

    @Alors("seul {string} a reçu un lien de signature")
    public void seulInvite(String nom) {
        assertThat(invitations.pour(enveloppe)).hasSize(1);
        assertThat(invitationsDe(nom)).hasSize(1);
    }

    @Alors("{string} a reçu un lien de signature")
    public void aRecuLien(String nom) {
        assertThat(invitationsDe(nom)).isNotEmpty();
    }

    @Alors("{string} n'a reçu aucun lien de signature")
    public void aucunLien(String nom) {
        assertThat(invitationsDe(nom)).isEmpty();
    }

    @Alors("seule l'empreinte du lien de {string} est conservée")
    public void empreinteSeule(String nom) throws Exception {
        String jeton = lien(nom);
        assertThat(jeton.length()).as("256 bits").isGreaterThanOrEqualTo(43);
        assertThat(base().queryForObject("SELECT count(*) FROM lien_signature WHERE empreinte_jeton = ?", Integer.class, jeton)).isZero();
        assertThat(base().queryForObject("SELECT count(*) FROM lien_signature WHERE empreinte_jeton = ?", Integer.class, sha256(jeton))).isEqualTo(1);
    }

    @Quand("{string} ouvre son lien de signature")
    public void ouvre(String nom) throws Exception {
        MockHttpServletResponse r = ouvrirLien(lien(nom));
        if (r.getStatus() == 200) {
            vues.put(nom, api.corps());
        }
    }

    @Etantdonné("{string} a ouvert sa session de signataire")
    public void aOuvert(String nom) throws Exception {
        ouvre(nom);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
    }

    @Etantdonné("{string} a ouvert sa session de signataire et consenti")
    public void aOuvertEtConsenti(String nom) throws Exception {
        aOuvert(nom);
        consentAffichee(nom);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
    }

    @Quand("on ouvre un lien de signature inconnu")
    public void lienInconnu() throws Exception {
        ouvrirLien("inconnu-" + UUID.randomUUID());
    }

    @Quand("on ouvre un lien de signature démesuré")
    public void lienDemesure() throws Exception {
        ouvrirLien("x".repeat(101));
    }

    @Alors("le lien de signature de {string} rend le statut {int}")
    public void lienRend(String nom, int statut) throws Exception {
        MockHttpServletResponse r = ouvrirLien(lien(nom));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(statut);
    }

    @Alors("la session de {string} lui permet d'agir sans consentement encore donné")
    public void peutAgir(String nom) {
        JsonNode v = vues.get(nom);
        assertThat(v.get("nom").asString()).isEqualTo(nom);
        assertThat(v.get("peutAgir").asBoolean()).isTrue();
        assertThat(v.get("aConsenti").asBoolean()).isFalse();
        assertThat(v.get("texteConsentement").asString()).isNotBlank();
    }

    @Alors("le type de problème rendu est {string}")
    public void typeProbleme(String type) throws Exception {
        assertThat(api.reponse().getContentType()).contains("problem+json");
        assertThat(api.corps().get("type").asString()).endsWith("/" + type);
    }

    // ---- Consentement ----

    @Quand("{string} consent à la version de consentement affichée")
    public void consentAffichee(String nom) throws Exception {
        depuisSession(nom, post("/api/v1/signataire/consentement"), Map.of("version", vues.get(nom).get("versionConsentement").asString()));
    }

    @Quand("{string} consent à la version de consentement {string}")
    public void consentVersion(String nom, String version) throws Exception {
        depuisSession(nom, post("/api/v1/signataire/consentement"), Map.of("version", version));
    }

    @Quand("on consent sans session de signataire")
    public void consentSansSession() throws Exception {
        api.executer(post("/api/v1/signataire/consentement").contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"v\"}"));
    }

    @Quand("on consent avec une session de signataire inconnue")
    public void consentSessionInconnue() throws Exception {
        api.executer(post("/api/v1/signataire/consentement").header(SESSION, "session-" + UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON).content("{\"version\":\"v\"}"));
    }

    @Etantdonné("la session de {string} a expiré")
    public void sessionExpiree(String nom) throws Exception {
        base().update("UPDATE session_signataire SET expire_le = now() - interval '1 second' WHERE empreinte_jeton = ?", sha256(jetonSession(nom)));
    }

    @Alors("l'empreinte consignée est celle du texte de consentement affiché à {string}")
    public void empreinteTexte(String nom) throws Exception {
        assertThat(api.corps().get("empreinteTexte").asString()).isEqualTo(sha256(vues.get(nom).get("texteConsentement").asString()));
    }

    @Alors("la session rouverte de {string} retient son consentement")
    public void consentementRetenu(String nom) throws Exception {
        MockHttpServletResponse r = ouvrirLien(lien(nom));
        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(api.corps().get("aConsenti").asBoolean()).isTrue();
    }

    // ---- Actions du signataire ----

    @Quand("{string} signe depuis sa session")
    public void signe(String nom) throws Exception {
        depuisSession(nom, post("/api/v1/signataire/signature"), Map.of("nomSaisi", nom));
    }

    @Etantdonné("{string} a signé depuis sa session")
    public void aSigne(String nom) throws Exception {
        signe(nom);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(204);
    }

    @Quand("{string} refuse de signer depuis sa session")
    public void refuse(String nom) throws Exception {
        depuisSession(nom, post("/api/v1/signataire/refus"), Map.of("motif", valeurs("motif-refus").get(0).get("code").asString()));
    }

    @Quand("l'application d'envoi annule l'enveloppe")
    public void annule() throws Exception {
        appel(post("/api/v1/envelopes/" + enveloppe + "/cancel"), null);
    }

    // ---- Code à usage unique ----

    @Quand("{string} demande un code par le canal {string}")
    public void demandeCode(String nom, String canal) throws Exception {
        depuisSession(nom, post("/api/v1/signataire/code"), Map.of("canal", code("canal-code", canal)));
    }

    @Quand("{string} demande un code par un canal absent du référentiel")
    public void demandeCodeCanalInconnu(String nom) throws Exception {
        depuisSession(nom, post("/api/v1/signataire/code"), Map.of("canal", "inconnu-" + UUID.randomUUID().toString().substring(0, 8)));
    }

    /** Code du dernier courriel déposé pour ce signataire. */
    String codeRecuParCourriel(String nom) {
        String corps = base().queryForObject("SELECT corps FROM courriel_sortant WHERE destinataire = ? ORDER BY cree_le DESC LIMIT 1",
                String.class, courriels.get(nom));
        String code = corps.replaceAll("(?s).*?(\\d{6}).*", "$1");
        assertThat(code).as("le code figure dans le courriel").hasSize(6);
        return code;
    }

    MockHttpServletResponse verifierCode(String nom, String code) throws Exception {
        return depuisSession(nom, post("/api/v1/signataire/code/verification"), Map.of("code", code));
    }

    private String codeErrone(String nom) {
        String recu = base().queryForObject("SELECT corps FROM courriel_sortant WHERE destinataire = ? ORDER BY cree_le DESC LIMIT 1",
                String.class, courriels.get(nom)).replaceAll("(?s).*?(\\d{6}).*", "$1");
        return "000000".equals(recu) ? "111111" : "000000";
    }

    @Quand("{string} saisit le code reçu par courriel")
    public void saisitCode(String nom) throws Exception {
        verifierCode(nom, codeRecuParCourriel(nom));
    }

    @Quand("{string} saisit {int} codes erronés")
    public void saisitErrones(String nom, int fois) throws Exception {
        for (int i = 0; i < fois; i++) {
            verifierCode(nom, codeErrone(nom));
        }
    }

    @Quand("{string} saisit un code sans en avoir demandé")
    public void saisitSansDemande(String nom) throws Exception {
        verifierCode(nom, "123456");
    }

    @Alors("le code est accepté")
    public void codeAccepte() throws Exception {
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
        assertThat(api.corps().get("valide").asBoolean()).isTrue();
    }

    @Alors("le code est refusé et il reste {int} essais")
    public void codeRefuse(int restants) throws Exception {
        assertThat(api.corps().get("valide").asBoolean()).isFalse();
        assertThat(api.corps().get("essaisRestants").asInt()).isEqualTo(restants);
    }

    @Alors("le code reçu par {string} n'est conservé nulle part en clair")
    public void codePasEnClair(String nom) {
        assertThat(base().queryForObject("SELECT count(*) FROM defi_code WHERE empreinte_code LIKE ?", Integer.class,
                "%" + codeRecuParCourriel(nom) + "%")).isZero();
    }

    @Alors("la session de {string} atteint le niveau d'authentification {string}")
    public void niveauAtteint(String nom, String niveau) throws Exception {
        assertThat(base().queryForObject("SELECT niveau_atteint FROM session_signataire WHERE empreinte_jeton = ?", String.class,
                sha256(jetonSession(nom)))).isEqualTo(code("niveau-authentification", niveau));
    }

    // ---- Relances ----

    @Etantdonné("le dernier envoi du lien de {string} remonte au-delà de la fréquence de relance")
    public void envoiAncien(String nom) {
        liensPrecedents.put(nom, lien(nom));
        base().update("UPDATE lien_signature SET emis_le = now() - make_interval(secs => ?) WHERE signataire_id = ?::uuid AND revoque_le IS NULL",
                frequenceRelance.plusHours(1).toSeconds(), signataires.get(nom));
    }

    @Etantdonné("{string} a déjà reçu le nombre maximal de relances")
    public void maximumAtteint(String nom) {
        base().update("UPDATE lien_signature SET rang_relance = ? WHERE signataire_id = ?::uuid AND revoque_le IS NULL", relancesMax, signataires.get(nom));
    }

    @Quand("la tâche des relances passe")
    public void tacheRelances() {
        invitationsAvant = invitations.pour(enveloppe).size();
        relances.executer();
    }

    @Alors("{string} reçoit une relance portant un nouveau lien")
    public void relanceRecue(String nom) {
        List<Map<String, String>> recues = invitationsDe(nom);
        Map<String, String> derniere = recues.get(recues.size() - 1);
        assertThat(invitations.pour(enveloppe)).hasSize(invitationsAvant + 1);
        assertThat(derniere.get("modele")).isEqualTo("relance");
        assertThat(derniere.get("jeton")).isNotEqualTo(liensPrecedents.get(nom));
    }

    @Alors("l'ancien lien de {string} ne s'ouvre plus et le nouveau s'ouvre")
    public void ancienRevoque(String nom) throws Exception {
        assertThat(ouvrirLien(liensPrecedents.get(nom)).getStatus()).isEqualTo(404);
        assertThat(ouvrirLien(lien(nom)).getStatus()).isEqualTo(200);
    }

    @Alors("aucune relance n'est émise")
    public void aucuneRelance() {
        assertThat(invitations.pour(enveloppe)).hasSize(invitationsAvant);
    }

    // ---- Session intégrée ----

    private MockHttpServletResponse demanderIntegree(JwtRequestPostProcessor qui, String nom, List<String> actions, String attestation,
                                                     String niveau) throws Exception {
        Map<String, Object> corps = new HashMap<>(Map.of("signataire", signataires.get(nom), "actions", actions));
        if (attestation != null) {
            corps.put("attestation", attestation);
        }
        if (niveau != null) {
            corps.put("niveau", niveau);
        }
        demandeIntegree = Instant.now();
        MockHttpServletResponse r = api.executer(post("/api/v1/envelopes/" + enveloppe + "/sessions").with(qui)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps)));
        if (r.getStatus() == 201) {
            lienIntegre = api.corps().get("url").asString().replaceAll(".*/integre/", "");
        }
        return r;
    }

    @Quand("l'application d'envoi demande une session intégrée pour {string} avec l'action {string}")
    public void integree(String nom, String action) throws Exception {
        demanderIntegree(jetonApplication(), nom, List.of(code("action-signataire", action)), null, null);
    }

    @Etantdonné("l'application d'envoi a obtenu une session intégrée pour {string} avec l'action {string}")
    public void integreeObtenue(String nom, String action) throws Exception {
        integree(nom, action);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(201);
    }

    @Quand("l'application d'envoi demande une session intégrée pour {string} avec une action absente du référentiel")
    public void integreeActionInconnue(String nom) throws Exception {
        demanderIntegree(jetonApplication(), nom, List.of("action-" + UUID.randomUUID()), null, null);
    }

    @Quand("l'application d'envoi demande une session intégrée pour {string} sans action")
    public void integreeSansAction(String nom) throws Exception {
        demanderIntegree(jetonApplication(), nom, List.of(), null, null);
    }

    @Quand("l'application d'envoi, sans la portée {string}, demande une session intégrée pour {string}")
    public void integreeSansPortee(String portee, String nom) throws Exception {
        String retiree = code("portee-api", portee);
        List<String> reduites = portees().stream().filter(p -> !p.equals(retiree)).toList();
        demanderIntegree(jetonApplication(app, reduites), nom, List.of(code("action-signataire", "signer")), null, null);
    }

    @Quand("une autre application de {string} demande une session intégrée pour {string}")
    public void integreeAutreApplication(String organisation, String nom) throws Exception {
        Application voisine = nouvelleApplication(organisation);
        demanderIntegree(jetonApplication(voisine, portees()), nom, List.of(code("action-signataire", "signer")), null, null);
    }

    @Alors("la session intégrée expire au terme de la durée configurée")
    public void expireDuree() throws Exception {
        Instant expire = Instant.parse(api.corps().get("expireLe").asString());
        assertThat(expire).isAfter(demandeIntegree).isBeforeOrEqualTo(Instant.now().plus(dureeIntegree));
    }

    @Quand("{string} ouvre la session intégrée")
    public void ouvreIntegree(String nom) throws Exception {
        MockHttpServletResponse r = ouvrirLien(lienIntegre);
        if (r.getStatus() == 200) {
            vues.put(nom, api.corps());
        }
    }

    @Alors("la session de {string} ne permet que l'action {string}")
    public void seuleAction(String nom, String action) {
        List<String> actions = new ArrayList<>();
        vues.get(nom).get("actions").forEach(a -> actions.add(a.asString()));
        assertThat(actions).containsExactly(action);
    }

    @Etantdonné("l'application d'envoi déclare les origines d'intégration {string} et {string}")
    public void origines(String une, String autre) {
        base().update("UPDATE application_cliente SET origines_integration = ARRAY[?, ?] WHERE client_id = ?", une, autre, app.clientId());
    }

    @Etantdonné("l'application d'envoi est révoquée")
    public void revoquee() {
        applications.revoquer(app);
    }

    @Etantdonné("la session intégrée a expiré")
    public void integreeExpiree() throws Exception {
        base().update("UPDATE lien_signature SET expire_le = now() - interval '1 second' WHERE empreinte_jeton = ?", sha256(lienIntegre));
    }

    private String ancetres(String jeton) throws Exception {
        MockHttpServletRequestBuilder r = get("/api/v1/signataire/integration/ancetres");
        if (jeton != null) {
            r = r.header("X-Jeton-Integration", jeton);
        }
        MockHttpServletResponse reponse = api.executer(r);
        assertThat(reponse.getStatus()).isEqualTo(204);
        assertThat(reponse.getHeader("Cache-Control")).isEqualTo("no-store");
        return reponse.getHeader("X-Ancetres");
    }

    @Alors("seules les pages des origines {string} et {string} peuvent afficher la session intégrée")
    public void ancetresDeclares(String une, String autre) throws Exception {
        assertThat(ancetres(lienIntegre).split(" ")).containsExactly(List.of(une, autre).stream().sorted().toArray(String[]::new));
    }

    @Alors("aucune page ne peut afficher la session intégrée")
    public void aucunAncetreIntegree() throws Exception {
        assertThat(ancetres(lienIntegre)).isEqualTo("'none'");
    }

    @Alors("aucune page ne peut afficher le lien d'invitation de {string}, ni un jeton inconnu ou absent")
    public void aucunAncetreInvitation(String nom) throws Exception {
        assertThat(ancetres(lien(nom))).isEqualTo("'none'");
        assertThat(ancetres("inconnu-" + UUID.randomUUID())).isEqualTo("'none'");
        assertThat(ancetres("x".repeat(101))).isEqualTo("'none'");
        assertThat(ancetres(null)).isEqualTo("'none'");
    }

    @Alors("la session intégrée ne s'ouvre plus")
    public void integreeFermee() throws Exception {
        assertThat(ouvrirLien(lienIntegre).getStatus()).isEqualTo(404);
    }

    // ---- Attestation de l'utilisateur par l'application (VS-044) ----

    private String attestation(String sujet, List<String> amr, long authTime) throws Exception {
        Instant t = Instant.now();
        JWTClaimsSet revendications = new JWTClaimsSet.Builder().issuer(app.clientId()).subject(sujet).audience(jetons.emetteur() + "/attestations")
                .jwtID(UUID.randomUUID().toString()).issueTime(Date.from(t)).expirationTime(Date.from(t.plusSeconds(60)))
                .claim("amr", amr).claim("auth_time", authTime).build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(app.cle().getKeyID()).build(), revendications);
        jwt.sign(new RSASSASigner(app.cle()));
        return jwt.serialize();
    }

    private String attestationRetenue;

    @Quand("l'application d'envoi demande une session intégrée pour {string}, attestée au niveau {string} par une seconde preuve récente")
    public void integreeAttestee(String nom, String niveau) throws Exception {
        attestationRetenue = attestation(sujets.get(nom), List.of("pwd", "otp"), Instant.now().minusSeconds(60).getEpochSecond());
        demanderIntegree(jetonApplication(), nom, List.of(code("action-signataire", "signer")), attestationRetenue, code("niveau-authentification", niveau));
    }

    @Quand("l'application d'envoi présente de nouveau la même attestation pour {string} au niveau {string}")
    public void attestationRejouee(String nom, String niveau) throws Exception {
        demanderIntegree(jetonApplication(), nom, List.of(code("action-signataire", "signer")), attestationRetenue, code("niveau-authentification", niveau));
    }

    @Quand("l'application d'envoi demande une session intégrée pour {string}, attestée pour un autre utilisateur")
    public void attestationAutreSujet(String nom) throws Exception {
        demanderIntegree(jetonApplication(), nom, List.of(code("action-signataire", "signer")),
                attestation("quelqu-un-d-autre-" + UUID.randomUUID(), List.of("pwd", "otp"), Instant.now().getEpochSecond()), null);
    }

    @Quand("l'application d'envoi demande une session intégrée pour {string}, au niveau {string} sans seconde preuve")
    public void attestationSansSecondePreuve(String nom, String niveau) throws Exception {
        demanderIntegree(jetonApplication(), nom, List.of(code("action-signataire", "signer")),
                attestation(sujets.get(nom), List.of("pwd"), Instant.now().getEpochSecond()), code("niveau-authentification", niveau));
    }

    @Quand("l'application d'envoi demande une session intégrée pour {string} sans attestation")
    public void sansAttestation(String nom) throws Exception {
        demanderIntegree(jetonApplication(), nom, List.of(code("action-signataire", "signer")), null, null);
    }

    @Alors("la session ouverte de {string} part du niveau d'authentification {string}")
    public void niveauDeDepart(String nom, String niveau) throws Exception {
        niveauAtteint(nom, niveau);
    }
}
