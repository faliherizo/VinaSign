package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ca.vinaitsolution.vinasign.commun.domain.Libelles;
import ca.vinaitsolution.vinasign.referentiel.domain.CodeReferentiel;
import ca.vinaitsolution.vinasign.referentiel.domain.ValeurReferentiel;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest;
import ca.vinaitsolution.vinasign.support.ApplicationsDeTest.Application;
import ca.vinaitsolution.vinasign.support.Fabrique;
import ca.vinaitsolution.vinasign.support.ReferentielsSql;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import io.cucumber.datatable.DataTable;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseDataSource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Enveloppes : acteurs (applications clientes et utilisateurs du portail), création, signataires, pilotage, liste et
 * consommation. Organisations, applications et enveloppes sont désignées par un nom de scénario ; leurs identifiants sont
 * générés. Les codes de référentiel (mode, langue, type de signataire) sont découverts par l'API des référentiels.
 * Les autres classes d'étapes d'enveloppe partagent cet état en injectant cette classe.
 */
public class EtapesEnveloppe {

    /** Portées d'une application qui gère ses enveloppes de bout en bout. */
    static final List<String> PORTEES = List.of("enveloppes-creer", "enveloppes-lire", "enveloppes-envoyer", "documents-deposer",
            "signataires-gerer", "preuves-lire", "documents-telecharger");

    @Autowired
    Api api;

    /** Accès direct : Api est un mandataire de portée scénario, ses champs ne se lisent pas à travers lui. */
    @Autowired
    tools.jackson.databind.ObjectMapper json;

    @Autowired
    org.springframework.test.web.servlet.MockMvc mvc;

    @Autowired
    ApplicationsDeTest applications;

    @Autowired
    ReferentielsSql referentiels;

    @Autowired
    @LiquibaseDataSource
    DataSource proprietaire;

    private final Map<String, UUID> organisations = new HashMap<>();
    private final Map<String, JwtRequestPostProcessor> acteurs = new HashMap<>();
    private final Map<String, UUID> organisationDeActeur = new HashMap<>();
    private final Map<String, List<String>> creeesPar = new HashMap<>();
    /** Signataires de l'enveloppe courante : nom → identifiant. */
    final Map<String, String> signataires = new LinkedHashMap<>();
    /** Courriel généré de chaque signataire, jamais une donnée réelle. */
    final Map<String, String> courriels = new LinkedHashMap<>();
    private String enveloppe;
    private String createur;
    private String referenceExterne;
    private ObjectNode derniereDemande;
    private String derniereCle;
    private String premiereReponse;
    private JsonNode pageListee;
    private final List<String> listees = new ArrayList<>();
    private int pagesLues;

    // ---------------------------------------------------------------- outils partagés

    JdbcTemplate base() {
        return new JdbcTemplate(proprietaire);
    }

    String enveloppe() {
        assertThat(enveloppe).as("aucune enveloppe dans ce scénario").isNotNull();
        return enveloppe;
    }

    String createur() {
        return createur;
    }

    UUID organisationDe(String acteur) {
        assertThat(organisationDeActeur).as("acteur inconnu du scénario : " + acteur).containsKey(acteur);
        return organisationDeActeur.get(acteur);
    }

    /** Retient une enveloppe créée par une autre voie (un modèle, VS-062) comme enveloppe du scénario, avec ses signataires. */
    void retenir(JsonNode creee, String acteur) {
        enveloppe = creee.get("id").asString();
        createur = acteur;
        signataires.clear();
        creee.get("signataires").forEach(s -> signataires.put(s.get("nom").asString(), s.get("id").asString()));
    }

    UUID organisation(String nom) {
        return organisations.computeIfAbsent(nom, n -> {
            UUID id = UUID.randomUUID();
            applications.organisationActive(id);
            return id;
        });
    }

    JwtRequestPostProcessor acteur(String nom) {
        assertThat(acteurs).as("acteur inconnu du scénario : " + nom).containsKey(nom);
        return acteurs.get(nom);
    }

    MockHttpServletResponse appel(String acteur, MockHttpServletRequestBuilder requete, Object corps) throws Exception {
        MockHttpServletRequestBuilder r = requete.with(acteur(acteur)).header("Idempotency-Key", UUID.randomUUID().toString());
        if (corps != null) {
            r = r.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corps));
        }
        return api.executer(r);
    }

    JsonNode corps(MockHttpServletResponse r) throws Exception {
        return json.readTree(r.getContentAsString(StandardCharsets.UTF_8));
    }

    /** Premier code d'un référentiel qui satisfait le critère, lu par l'API publique. */
    String code(String referentiel, Predicate<JsonNode> critere) throws Exception {
        for (JsonNode v : valeurs(referentiel)) {
            if (critere.test(v)) {
                return v.get("code").asString();
            }
        }
        throw new IllegalStateException("Aucune valeur de " + referentiel + " ne convient.");
    }

    /** Code d'une valeur initiale, désignée par son code : le référentiel servi par l'API doit la contenir. */
    String codeExistant(String referentiel, String code) throws Exception {
        return code(referentiel, v -> v.get("code").asString().equals(code));
    }

    JsonNode valeurs(String referentiel) throws Exception {
        MockHttpServletResponse r = mvc.perform(get("/api/v1/referentiels/" + referentiel)).andReturn().getResponse();
        return corps(r).get("valeurs");
    }

    JsonNode consulter() throws Exception {
        MockHttpServletResponse r = appel(createur, get("/api/v1/envelopes/" + enveloppe()), null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return corps(r);
    }

    List<String> sortants() {
        return base().queryForList("""
                SELECT s.nom FROM evenement_sortant s JOIN evenement_enveloppe e ON e.id = s.evenement_id
                WHERE e.enveloppe_id = ?::uuid ORDER BY s.cree_le, s.nom""", String.class, enveloppe());
    }

    private static List<String> liste(String texte) {
        return Arrays.stream(texte.split(",\\s*")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    private static String sansAccent(String nom) {
        return Normalizer.normalize(nom, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replaceAll("[^A-Za-z0-9]", "").toLowerCase();
    }

    // ---------------------------------------------------------------- acteurs

    private void application(String nom, String organisation, List<String> portees) {
        Application a = applications.enregistrer(organisation(organisation), portees.toArray(String[]::new));
        acteurs.put(nom, jwt().jwt(j -> j.subject(a.clientId()).claim("org", a.organisation().toString()).claim("client_id", a.clientId()))
                .authorities(portees.stream().<GrantedAuthority>map(p -> new SimpleGrantedAuthority("SCOPE_" + p)).toList()));
        organisationDeActeur.put(nom, a.organisation());
    }

    @Etantdonné("{string}, une application de {string} qui gère des enveloppes")
    public void applicationQuiGere(String nom, String organisation) {
        application(nom, organisation, PORTEES);
    }

    @Etantdonné("{string}, une application de {string} qui n'a que la portée d'enveloppe {string}")
    public void applicationRestreinte(String nom, String organisation, String portee) {
        application(nom, organisation, List.of(portee));
    }

    @Etantdonné("{string}, utilisateur des enveloppes de {string} au rôle {string}")
    public void utilisateur(String nom, String organisation, String role) {
        UUID org = organisation(organisation);
        acteurs.put(nom, jwt().jwt(j -> j.subject("utilisateur-" + UUID.randomUUID()).claim("org", org.toString()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role)));
        organisationDeActeur.put(nom, org);
    }

    @Etantdonné("{string}, un jeton d'utilisateur de {string} qui porte la portée d'enveloppe {string} sans être une application")
    public void utilisateurAvecPortee(String nom, String organisation, String portee) {
        UUID org = organisation(organisation);
        acteurs.put(nom, jwt().jwt(j -> j.claim("org", org.toString())).authorities(new SimpleGrantedAuthority("SCOPE_" + portee)));
        organisationDeActeur.put(nom, org);
    }

    // ---------------------------------------------------------------- création (CreerEnveloppe)

    private ObjectNode demande(String mode, Instant echeance) throws Exception {
        referenceExterne = "BDD-" + UUID.randomUUID();
        return json.createObjectNode().put("externalReference", referenceExterne).put("mode", codeExistant("mode-enveloppe", mode))
                .put("expiresAt", echeance.toString());
    }

    private MockHttpServletResponse creer(String acteur, ObjectNode demande, String cle) throws Exception {
        derniereDemande = demande;
        derniereCle = cle;
        MockHttpServletRequestBuilder r = post("/api/v1/envelopes").with(acteur(acteur)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(demande));
        if (cle != null) {
            r = r.header("Idempotency-Key", cle);
        }
        MockHttpServletResponse reponse = api.executer(r);
        if (reponse.getStatus() == 201) {
            enveloppe = corps(reponse).get("id").asString();
            createur = acteur;
            creeesPar.computeIfAbsent(acteur, a -> new ArrayList<>()).add(enveloppe);
            signataires.clear();
            courriels.clear();
        }
        return reponse;
    }

    @Quand("{string} crée une enveloppe en mode {string}")
    public void creerEnveloppe(String acteur, String mode) throws Exception {
        premiereReponse = creer(acteur, demande(mode, Instant.now().plusSeconds(86400)), UUID.randomUUID().toString())
                .getContentAsString(StandardCharsets.UTF_8);
    }

    @Etantdonné("{string} a créé une enveloppe en mode {string}")
    public void enveloppeCreee(String acteur, String mode) throws Exception {
        creerEnveloppe(acteur, mode);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(201);
    }

    @Etantdonné("{string} a créé {int} enveloppes en mode {string}")
    public void enveloppesCreees(String acteur, int nombre, String mode) throws Exception {
        for (int i = 0; i < nombre; i++) {
            enveloppeCreee(acteur, mode);
        }
    }

    @Quand("{string} crée une enveloppe en mode {string} sans clé d'idempotence")
    public void creerSansCle(String acteur, String mode) throws Exception {
        creer(acteur, demande(mode, Instant.now().plusSeconds(86400)), null);
    }

    @Quand("{string} crée une enveloppe en mode {string} pour la juridiction {string}")
    public void creerDansJuridiction(String acteur, String mode, String juridiction) throws Exception {
        creer(acteur, demande(mode, Instant.now().plusSeconds(86400)).put("jurisdiction", codeExistant("juridiction", juridiction)),
                UUID.randomUUID().toString());
    }

    @Quand("{string} crée une enveloppe en mode {string} pour une juridiction absente du référentiel")
    public void creerDansJuridictionInconnue(String acteur, String mode) throws Exception {
        creer(acteur, demande(mode, Instant.now().plusSeconds(86400)).put("jurisdiction", "bdd-" + UUID.randomUUID().toString().substring(0, 8)),
                UUID.randomUUID().toString());
    }

    @Alors("l'enveloppe relève de la juridiction {string}")
    public void juridiction(String juridiction) throws Exception {
        assertThat(consulter().get("juridiction").asString()).isEqualTo(juridiction);
    }

    @Alors("l'enveloppe relève de la juridiction de la plateforme")
    public void juridictionDeLaPlateforme() throws Exception {
        JsonNode juridiction = consulter().get("juridiction");
        assertThat(juridiction == null || juridiction.isNull()).as("aucune juridiction propre").isTrue();
    }

    @Quand("{string} renvoie la même demande de création d'enveloppe avec la même clé d'idempotence")
    public void rejouer(String acteur) throws Exception {
        creer(acteur, derniereDemande, derniereCle);
    }

    @Quand("{string} envoie une autre demande de création d'enveloppe avec la même clé d'idempotence")
    public void autreDemandeMemeCle(String acteur) throws Exception {
        creer(acteur, derniereDemande.deepCopy().put("externalReference", "AUTRE-" + UUID.randomUUID()), derniereCle);
    }

    @Quand("{string} crée une enveloppe de même référence externe")
    public void memeReference(String acteur) throws Exception {
        creer(acteur, derniereDemande.deepCopy(), UUID.randomUUID().toString());
    }

    @Alors("la réponse rejoue la création de l'enveloppe sans en créer une seconde")
    public void rejeu() throws Exception {
        assertThat(api.reponse().getHeader("Idempotent-Replayed")).isEqualTo("true");
        assertThat(corps(api.reponse())).isEqualTo(json.readTree(premiereReponse));
        assertThat(base().queryForObject("SELECT count(*) FROM enveloppe WHERE reference_externe = ?", Integer.class, referenceExterne))
                .isEqualTo(1);
    }

    @Etantdonné("le plan de {string} n'admet qu'une enveloppe par mois")
    public void quota(String organisation) {
        String plan = Fabrique.codeUnique("plan-bdd");
        UUID org = organisation(organisation);
        referentiels.ajouterValeurOrganisation("plan", org, new ValeurReferentiel(new CodeReferentiel(plan),
                Libelles.de(Map.of("fr", "Plan d'essai " + plan, "en", "Trial plan " + plan)), 9,
                Map.of("requetesParMinute", "1000", "enveloppesParMois", "1"), true));
        base().update("UPDATE organisation SET plan = ? WHERE id = ?", plan, org);
    }

    // ---------------------------------------------------------------- refus et état

    @Alors("l'API des enveloppes refuse avec le motif {string}")
    public void refus(String motif) throws Exception {
        MockHttpServletResponse r = api.reponse();
        assertThat(r.getStatus()).as(r.getContentAsString()).isBetween(400, 499);
        assertThat(corps(r).path("type").asString()).as(r.getContentAsString()).endsWith("/" + motif);
    }

    @Alors("l'enveloppe est au statut {string}")
    public void statut(String statut) throws Exception {
        assertThat(consulter().get("statut").asString()).isEqualTo(statut);
    }

    @Alors("le journal de l'enveloppe relate dans l'ordre {string}")
    public void journal(String types) throws Exception {
        assertThat(consulter().get("evenements").findValuesAsString("type")).containsExactlyElementsOf(liste(types));
    }

    @Alors("le journal de l'enveloppe relate {string}")
    public void journalContient(String types) throws Exception {
        assertThat(consulter().get("evenements").findValuesAsString("type")).containsAll(liste(types));
    }

    @Alors("la boîte d'envoi des webhooks de l'enveloppe contient exactement {string}")
    public void webhooks(String noms) {
        assertThat(sortants()).containsExactlyInAnyOrderElementsOf(liste(noms));
    }

    // ---------------------------------------------------------------- signataires (DefinirSignataires)

    /** Signataires dans l'ordre, chacun avec son niveau exigé (nul : aucun). */
    void designesAvecNiveaux(String acteur, List<String> noms, List<String> niveaux) throws Exception {
        ArrayNode liste = json.createArrayNode();
        for (int i = 0; i < noms.size(); i++) {
            ObjectNode s = signataire(noms.get(i), i + 1);
            if (niveaux.get(i) != null) {
                s.put("niveau", niveaux.get(i));
            }
            liste.add(s);
        }
        MockHttpServletResponse r = definir(acteur, liste);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    }

    private ObjectNode signataire(String nom, int ordre) throws Exception {
        String courriel = sansAccent(nom) + "-" + UUID.randomUUID().toString().substring(0, 6) + "@exemple.ca";
        courriels.put(nom, courriel);
        return json.createObjectNode().put("nom", nom).put("courriel", courriel).put("langue", code("langue", v -> true))
                .put("type", code("type-signataire", v -> v.path("attributs").path("exigeCourriel").asString().equals("true")))
                .put("ordre", ordre);
    }

    private MockHttpServletResponse definir(String acteur, ArrayNode liste) throws Exception {
        MockHttpServletResponse r = appel(acteur, put("/api/v1/envelopes/" + enveloppe() + "/signers"), liste);
        if (r.getStatus() == 200) {
            signataires.clear();
            corps(r).get("signataires").forEach(s -> signataires.put(s.get("nom").asString(), s.get("id").asString()));
        }
        return r;
    }

    @Quand("{string} désigne les signataires de l'enveloppe :")
    public void designer(String acteur, DataTable table) throws Exception {
        ArrayNode liste = json.createArrayNode();
        for (Map<String, String> ligne : table.asMaps()) {
            liste.add(signataire(ligne.get("nom"), Integer.parseInt(ligne.get("ordre"))));
        }
        definir(acteur, liste);
    }

    @Etantdonné("{string} a désigné les signataires de l'enveloppe {string} dans cet ordre")
    public void designes(String acteur, String noms) throws Exception {
        ArrayNode liste = json.createArrayNode();
        List<String> tous = liste(noms);
        for (int i = 0; i < tous.size(); i++) {
            liste.add(signataire(tous.get(i), i + 1));
        }
        MockHttpServletResponse r = definir(acteur, liste);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
    }

    @Quand("{string} désigne un signataire d'un type qui exige {string} sans le fournir")
    public void sansExigence(String acteur, String exigence) throws Exception {
        ObjectNode s = json.createObjectNode().put("nom", "Signataire incomplet").put("langue", code("langue", v -> true))
                .put("type", code("type-signataire", v -> v.path("attributs").path(exigence).asString().equals("true"))).put("ordre", 1);
        definir(acteur, json.createArrayNode().add(s));
    }

    @Quand("{string} désigne un signataire d'un type qui exige {string} en le fournissant")
    public void avecExigence(String acteur, String exigence) throws Exception {
        ObjectNode s = json.createObjectNode().put("nom", "Signataire complet").put("langue", code("langue", v -> true))
                .put("type", code("type-signataire", v -> v.path("attributs").path(exigence).asString().equals("true"))).put("ordre", 1)
                .put("courriel", "complet-" + UUID.randomUUID().toString().substring(0, 6) + "@exemple.ca")
                .put("sujetExterne", "utilisateur-" + UUID.randomUUID());
        definir(acteur, json.createArrayNode().add(s));
    }

    @Quand("{string} désigne un signataire dans une langue absente du référentiel")
    public void langueInconnue(String acteur) throws Exception {
        ObjectNode s = signataire("Alice", 1).put("langue", Fabrique.codeUnique("xx"));
        definir(acteur, json.createArrayNode().add(s));
    }

    @Quand("{string} désigne une liste vide de signataires")
    public void listeVide(String acteur) throws Exception {
        definir(acteur, json.createArrayNode());
    }

    @Alors("seul {string} peut agir parmi les signataires de l'enveloppe")
    public void seulPeutAgir(String nom) throws Exception {
        Map<String, Boolean> peutAgir = new HashMap<>();
        consulter().get("signataires").forEach(s -> peutAgir.put(s.get("nom").asString(), s.get("peutAgir").asBoolean()));
        assertThat(peutAgir).hasSize(signataires.size());
        peutAgir.forEach((n, agit) -> assertThat(agit).as(n).isEqualTo(n.equals(nom)));
    }

    @Alors("la vue de l'enveloppe ne révèle aucun courriel de signataire")
    public void sansCourriel() throws Exception {
        String vue = consulter().toString();
        courriels.values().forEach(c -> assertThat(vue).doesNotContain(c));
    }

    // ---------------------------------------------------------------- pilotage (PiloterEnveloppe)

    @Quand("{string} envoie l'enveloppe")
    public void envoyer(String acteur) throws Exception {
        appel(acteur, post("/api/v1/envelopes/" + enveloppe() + "/send"), null);
    }

    @Etantdonné("{string} a envoyé l'enveloppe")
    public void envoyee(String acteur) throws Exception {
        envoyer(acteur);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
    }

    @Quand("{string} annule l'enveloppe")
    public void annuler(String acteur) throws Exception {
        appel(acteur, post("/api/v1/envelopes/" + enveloppe() + "/cancel"), null);
    }

    @Quand("{string} consulte l'enveloppe")
    public void consulterPar(String acteur) throws Exception {
        appel(acteur, get("/api/v1/envelopes/" + enveloppe()), null);
    }

    @Quand("{string} consulte une enveloppe qui n'existe pas")
    public void consulterInconnue(String acteur) throws Exception {
        appel(acteur, get("/api/v1/envelopes/" + UUID.randomUUID()), null);
    }

    @Etantdonné("{string} a envoyé une enveloppe en mode {string} échéant dans {int} secondes, pour le signataire {string}")
    public void envoyeeEcheante(String acteur, String mode, int secondes, String nom) throws Exception {
        MockHttpServletResponse r = creer(acteur, demande(mode, Instant.now().plusSeconds(secondes)), UUID.randomUUID().toString());
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(201);
        designes(acteur, nom);
        envoyee(acteur);
    }

    // ---------------------------------------------------------------- liste (ListerEnveloppes)

    @Quand("{string} parcourt la liste des enveloppes par pages de {int}")
    public void parcourir(String acteur, int taille) throws Exception {
        listees.clear();
        pagesLues = 0;
        String requete = "?limite=" + taille;
        while (true) {
            MockHttpServletResponse r = appel(acteur, get("/api/v1/envelopes" + requete), null);
            assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
            JsonNode page = corps(r);
            page.get("elements").forEach(e -> listees.add(e.get("id").asString()));
            pagesLues++;
            if (page.get("suivant").isNull()) {
                return;
            }
            requete = "?limite=" + taille + "&apres=" + page.get("suivant").asString();
        }
    }

    @Quand("{string} liste les enveloppes {string}")
    public void lister(String acteur, String filtre) throws Exception {
        MockHttpServletResponse r = appel(acteur, get("/api/v1/envelopes" + filtre), null);
        listees.clear();
        if (r.getStatus() == 200) {
            pageListee = corps(r);
            pageListee.get("elements").forEach(e -> listees.add(e.get("id").asString()));
        }
    }

    @Alors("la liste parcourue tient en {int} pages")
    public void pages(int attendu) {
        assertThat(pagesLues).isEqualTo(attendu);
    }

    @Alors("la liste contient exactement les enveloppes de {string}, les plus récentes d'abord")
    public void listeExacte(String acteur) {
        assertThat(listees).containsExactlyElementsOf(creeesPar.getOrDefault(acteur, List.of()).reversed());
    }

    @Alors("la liste ne contient aucune enveloppe")
    public void listeVideAttendue() {
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(listees).isEmpty();
    }

    @Alors("la liste contient seulement l'enveloppe courante")
    public void seulementCourante() {
        assertThat(listees).containsExactly(enveloppe());
    }

    @Alors("la liste résume chaque enveloppe sans courriel de signataire")
    public void resumeSansCourriel() {
        assertThat(pageListee.toString()).doesNotContain("@exemple.ca").doesNotContain("\"courriel\"");
    }

    // ---------------------------------------------------------------- consommation (ReleverConsommation)

    @Etantdonné("{string} a envoyé une enveloppe en mode {string} pour le signataire {string}")
    public void envoyeePour(String acteur, String mode, String nom) throws Exception {
        enveloppeCreee(acteur, mode);
        designes(acteur, nom);
        envoyee(acteur);
    }

    @Etantdonné("{string} a annulé l'enveloppe")
    public void annulee(String acteur) throws Exception {
        annuler(acteur);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(200);
    }

    private static String aujourdhui() {
        return java.time.LocalDate.now(java.time.ZoneId.of("America/Toronto")).toString();
    }

    @Quand("{string} relève la consommation d'enveloppes du jour")
    public void releve(String acteur) throws Exception {
        appel(acteur, get("/api/v1/usage?du=" + aujourdhui() + "&au=" + aujourdhui()), null);
    }

    @Quand("{string} relève la consommation d'enveloppes du {string} au {string}")
    public void relevePeriode(String acteur, String du, String au) throws Exception {
        appel(acteur, get("/api/v1/usage?du=" + du + "&au=" + au), null);
    }

    @Alors("le relevé compte {int} enveloppes envoyées, {int} annulée après envoi et {int} annulée avant envoi")
    public void compte(int envoyees, int apres, int avant) throws Exception {
        JsonNode r = corps(api.reponse());
        assertThat(r.get("envoyees").asInt()).isEqualTo(envoyees);
        assertThat(r.get("annuleesApresEnvoi").asInt()).isEqualTo(apres);
        assertThat(r.get("annuleesAvantEnvoi").asInt()).isEqualTo(avant);
        assertThat(r.get("parMois").get(aujourdhui().substring(0, 7)).asInt()).isEqualTo(envoyees);
    }

    @Alors("l'export CSV de la consommation du jour, par {string}, compte {int} enveloppes pour le mois")
    public void csv(String acteur, int nombre) throws Exception {
        MockHttpServletResponse r = appel(acteur, get("/api/v1/usage.csv?du=" + aujourdhui() + "&au=" + aujourdhui()), null);
        assertThat(r.getHeader("Content-Disposition")).contains("attachment");
        assertThat(r.getContentAsString()).isEqualTo("mois,enveloppes\r\n" + aujourdhui().substring(0, 7) + "," + nombre + "\r\n");
    }
}
