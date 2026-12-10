package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ca.vinaitsolution.vinasign.commun.application.port.ExecutionOrganisation;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.enveloppe.application.port.ModelesEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleEnveloppe;
import ca.vinaitsolution.vinasign.enveloppe.domain.ModeleModifie;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Modèles d'enveloppe (VS-062), par l'API ; les codes de référentiel sont lus de l'API publique, désignés par leur code. */
public class EtapesModeles {

    private static final String RACINE = "/api/v1/templates";

    @Autowired
    EtapesEnveloppe enveloppes;

    @Autowired
    Api api;

    @Autowired
    ModelesEnveloppe modeles;

    @Autowired
    ExecutionOrganisation execution;

    private final Map<String, String> idDuModele = new HashMap<>();
    private final Map<String, String> auteurDuModele = new HashMap<>();

    // ---------------------------------------------------------------- enregistrement

    @Etantdonné("{string} a enregistré le modèle {string} aux rôles {string} puis {string}, chacun avec sa signature")
    public void enregistre(String acteur, String nom, String premier, String second) throws Exception {
        MockHttpServletResponse r = enveloppes.appel(acteur, post(RACINE), modele(nom, List.of(premier, second), List.of(premier, second)));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(201);
        idDuModele.put(nom, enveloppes.corps(r).get("id").asString());
        auteurDuModele.put(nom, acteur);
    }

    @Quand("{string} enregistre le modèle {string} au rôle {string}")
    public void enregistrer(String acteur, String nom, String role) throws Exception {
        MockHttpServletResponse r = enveloppes.appel(acteur, post(RACINE), modele(nom, List.of(role), List.of(role)));
        if (r.getStatus() == 201) {
            idDuModele.put(nom, enveloppes.corps(r).get("id").asString());
            auteurDuModele.put(nom, acteur);
        }
    }

    @Quand("{string} enregistre un modèle dont un champ vise le rôle absent {string}")
    public void champHorsRole(String acteur, String role) throws Exception {
        enveloppes.appel(acteur, post(RACINE), modele("Sans " + role, List.of("employe"), List.of("employe", role)));
    }

    @Quand("{string} enregistre un modèle dont deux rôles portent le code {string}")
    public void rolesEnDouble(String acteur, String role) throws Exception {
        enveloppes.appel(acteur, post(RACINE), modele("Doublon", List.of(role, role), List.of()));
    }

    @Quand("{string} enregistre un modèle dont le type de signataire est absent du référentiel")
    public void typeInconnu(String acteur) throws Exception {
        ObjectNode corps = modele("Type inconnu", List.of("employe"), List.of());
        ((ObjectNode) corps.get("roles").get(0)).put("type", "bdd-" + UUID.randomUUID().toString().substring(0, 8));
        enveloppes.appel(acteur, post(RACINE), corps);
    }

    @Quand("{string} révise le modèle {string} pour ne garder que le rôle {string}")
    public void reviser(String acteur, String nom, String role) throws Exception {
        enveloppes.appel(acteur, put(RACINE + "/" + id(nom)), modele(nom + " (révisé)", List.of(role), List.of(role)));
    }

    @Quand("deux révisions simultanées du modèle {string} visent la même version")
    public void revisionsSimultanees(String nom) {
        IdentifiantOrganisation organisation = new IdentifiantOrganisation(enveloppes.organisationDe(auteurDuModele.get(nom)));
        UUID id = UUID.fromString(id(nom));
        ModeleEnveloppe actuel = execution.pour(organisation, "bdd", () -> modeles.dernier(organisation, id).orElseThrow());
        ModeleEnveloppe suivant = actuel.reviser(actuel.nom(), actuel.mode(), actuel.roles(), actuel.champs(), Instant.now());
        execution.pour(organisation, "bdd", () -> {
            modeles.ajouter(suivant, "premiere-revision");
            return null;
        });
        assertThatThrownBy(() -> execution.pour(organisation, "bdd", () -> {
            modeles.ajouter(suivant, "seconde-revision");
            return null;
        })).isInstanceOf(ModeleModifie.class);
    }

    // ---------------------------------------------------------------- consultation

    @Quand("{string} consulte le modèle {string}")
    public void consulter(String acteur, String nom) throws Exception {
        enveloppes.appel(acteur, get(RACINE + "/" + id(nom)), null);
    }

    @Quand("{string} consulte la version {int} du modèle {string}")
    public void consulterVersion(String acteur, int version, String nom) throws Exception {
        enveloppes.appel(acteur, get(RACINE + "/" + id(nom)).param("version", String.valueOf(version)), null);
    }

    @Alors("le modèle {string} est à la version {int}, la version {int} restant consultable")
    public void versions(String nom, int derniere, int ancienne) throws Exception {
        String acteur = auteurDuModele.get(nom);
        consulter(acteur, nom);
        assertThat(api.corps().get("version").asInt()).isEqualTo(derniere);
        consulterVersion(acteur, ancienne, nom);
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(api.corps().get("version").asInt()).isEqualTo(ancienne);
        assertThat(api.corps().get("nom").asString()).isEqualTo(nom);
        assertThat(api.corps().get("roles")).hasSize(2);
    }

    @Alors("la liste des modèles de {string} ne montre que la version {int} du modèle {string}")
    public void liste(String acteur, int version, String nom) throws Exception {
        MockHttpServletResponse r = enveloppes.appel(acteur, get(RACINE), null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        List<JsonNode> duModele = new ArrayList<>();
        enveloppes.corps(r).forEach(m -> {
            if (m.get("id").asString().equals(id(nom))) {
                duModele.add(m);
            }
        });
        assertThat(duModele).singleElement().satisfies(m -> assertThat(m.get("version").asInt()).isEqualTo(version));
    }

    @Alors("{string} ne voit aucun modèle")
    public void aucun(String acteur) throws Exception {
        MockHttpServletResponse r = enveloppes.appel(acteur, get(RACINE), null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        assertThat(enveloppes.corps(r)).isEmpty();
    }

    // ---------------------------------------------------------------- enveloppe d'un modèle

    @Quand("{string} crée une enveloppe du modèle {string} pour {string} comme {string} et {string} comme {string}")
    public void creerEnveloppe(String acteur, String nom, String premier, String role1, String second, String role2) throws Exception {
        creer(acteur, nom, null, personnes(Map.of(premier, role1, second, role2), List.of(premier, second)));
    }

    @Quand("{string} crée une enveloppe de la version {int} du modèle {string} pour {string} comme {string} et {string} comme {string}")
    public void creerEnveloppeVersion(String acteur, int version, String nom, String premier, String role1, String second, String role2)
            throws Exception {
        creer(acteur, nom, version, personnes(Map.of(premier, role1, second, role2), List.of(premier, second)));
    }

    @Quand("{string} crée une enveloppe du modèle {string} pour {string} comme {string} seulement")
    public void creerIncomplete(String acteur, String nom, String personne, String role) throws Exception {
        creer(acteur, nom, null, personnes(Map.of(personne, role), List.of(personne)));
    }

    @Alors("les signataires de l'enveloppe sont {string} puis {string}, dans l'ordre des rôles")
    public void signataires(String premier, String second) throws Exception {
        JsonNode s = enveloppes.consulter().get("signataires");
        assertThat(s).hasSize(2);
        assertThat(s.get(0).get("nom").asString()).isEqualTo(premier);
        assertThat(s.get(0).get("ordre").asInt()).isEqualTo(1);
        assertThat(s.get(1).get("nom").asString()).isEqualTo(second);
        assertThat(s.get(1).get("ordre").asInt()).isEqualTo(2);
        assertThat(s.get(0).get("type").asString()).isEqualTo(enveloppes.codeExistant("type-signataire", "invite"));
        assertThat(s.get(1).get("niveauExige").asString()).isEqualTo(niveauExige());
        assertThat(s.get(0).get("niveauExige") == null || s.get(0).get("niveauExige").isNull()).isTrue();
    }

    @Alors("chaque signataire de l'enveloppe a le champ de signature de son rôle")
    public void champs() throws Exception {
        MockHttpServletResponse r = enveloppes.appel(enveloppes.createur(), get("/api/v1/envelopes/" + enveloppes.enveloppe() + "/fields"), null);
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        Map<String, String> libelleDuSignataire = new LinkedHashMap<>();
        enveloppes.corps(r).forEach(c -> libelleDuSignataire.put(c.get("signataire").asString(), c.get("libelle").asString()));
        assertThat(libelleDuSignataire).hasSize(2);
        enveloppes.signataires.forEach((nom, id) -> assertThat(libelleDuSignataire.get(id)).startsWith("Signature de "));
    }

    @Alors("le journal de l'enveloppe consigne la version {int} du modèle appliqué")
    public void journal(int version) {
        assertThat(enveloppes.base().queryForObject("""
                SELECT donnees ->> 'version' FROM evenement_enveloppe WHERE enveloppe_id = ?::uuid AND type = 'modele-applique'""",
                String.class, enveloppes.enveloppe())).isEqualTo(String.valueOf(version));
    }

    // ---------------------------------------------------------------- outils

    private void creer(String acteur, String nom, Integer version, ArrayNode personnes) throws Exception {
        ObjectNode corps = enveloppes.json.createObjectNode().put("externalReference", "BDD-" + UUID.randomUUID())
                .put("expiresAt", Instant.now().plusSeconds(86400).toString());
        if (version != null) {
            corps.put("version", version);
        }
        corps.set("signataires", personnes);
        MockHttpServletResponse r = enveloppes.appel(acteur, post(RACINE + "/" + id(nom) + "/envelopes"), corps);
        if (r.getStatus() == 201) {
            enveloppes.retenir(enveloppes.corps(r), acteur);
        }
    }

    private ArrayNode personnes(Map<String, String> roleDe, List<String> ordre) throws Exception {
        ArrayNode liste = enveloppes.json.createArrayNode();
        String langue = enveloppes.codeExistant("langue", "fr");
        for (String nom : ordre) {
            liste.addObject().put("role", roleDe.get(nom)).put("nom", nom).put("langue", langue)
                    .put("courriel", nom.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.test");
        }
        return liste;
    }

    private ObjectNode modele(String nom, List<String> roles, List<String> rolesDesChamps) throws Exception {
        ObjectNode corps = enveloppes.json.createObjectNode().put("nom", nom).put("mode", enveloppes.codeExistant("mode-enveloppe", "document"));
        ArrayNode r = corps.putArray("roles");
        String type = enveloppes.codeExistant("type-signataire", "invite");
        for (int i = 0; i < roles.size(); i++) {
            r.addObject().put("code", roles.get(i)).put("ordre", i + 1).put("type", type);
        }
        if (roles.size() > 1) {
            // Le dernier rôle exige un niveau d'authentification : il doit passer au signataire qui le tient.
            ((ObjectNode) r.get(roles.size() - 1)).put("niveau", niveauExige());
        }
        ArrayNode c = corps.putArray("champs");
        String signature = enveloppes.codeExistant("type-champ", "signature");
        for (int i = 0; i < rolesDesChamps.size(); i++) {
            c.addObject().put("role", rolesDesChamps.get(i)).put("type", signature).put("libelle", "Signature de " + rolesDesChamps.get(i))
                    .put("page", 1).put("x", 0.1).put("y", 0.1 + 0.2 * i).put("largeur", 0.3).put("hauteur", 0.1).put("obligatoire", true);
        }
        return corps;
    }

    private String niveauExige() throws Exception {
        return enveloppes.code("niveau-authentification", v -> true);
    }

    private String id(String nom) {
        assertThat(idDuModele).as("modèle inconnu du scénario : " + nom).containsKey(nom);
        return idDuModele.get(nom);
    }
}
