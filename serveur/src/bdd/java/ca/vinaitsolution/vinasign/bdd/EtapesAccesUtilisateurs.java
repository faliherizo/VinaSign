package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ca.vinaitsolution.vinasign.acces.infrastructure.securite.PortailProprietes;
import ca.vinaitsolution.vinasign.support.FournisseurIdentiteDeTest;
import ca.vinaitsolution.vinasign.support.FournisseurIdentiteDeTest.Personne;
import tools.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Utilisateurs du portail, de bout en bout : jetons signés par un fournisseur OIDC d'essai, vérifiés par le vrai décodeur
 * du portail. Les rôles sont découverts dans le référentiel role-portail par leurs attributs (portée, exigence de MFA).
 */
public class EtapesAccesUtilisateurs {

    @Autowired
    Api api;

    @Autowired
    tools.jackson.databind.ObjectMapper json;

    @Autowired
    org.springframework.test.web.servlet.MockMvc mvc;

    @Autowired
    EtapesSession session;

    @Autowired
    PortailProprietes portail;

    private Personne plateforme;
    private UUID organisation;
    private final Map<String, Personne> personnes = new HashMap<>();
    private final Map<String, UUID> utilisateurs = new HashMap<>();

    private static String courriel(String nom) {
        return nom.toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID() + "@exemple.ca";
    }

    private MockHttpServletResponse appel(MockHttpServletRequestBuilder r, Personne qui, String corps) throws Exception {
        r = r.header("Authorization", "Bearer " + FournisseurIdentiteDeTest.jeton(portail, qui));
        if (corps != null) {
            r = r.contentType(MediaType.APPLICATION_JSON).content(corps);
        }
        return api.executer(r);
    }

    private String role(Predicate<JsonNode> critere) throws Exception {
        return session.codeOu("role-portail", critere);
    }

    private static Predicate<JsonNode> portee(String portee, boolean exigeMfa) {
        return v -> portee.equals(v.path("attributs").path("portee").asString())
                && String.valueOf(exigeMfa).equals(v.path("attributs").path("exigeMfa").asString());
    }

    /** Rôles de portée organisation sans exigence de MFA, dans l'ordre du référentiel. */
    private List<String> rolesSansMfa() throws Exception {
        return session.valeurs("role-portail").stream().filter(portee("organisation", false)).map(v -> v.get("code").asString()).toList();
    }

    private String json(Object o) throws Exception {
        return json.writeValueAsString(o);
    }

    @Etantdonné("l'organisation {string} créée au portail par un administrateur de la plateforme inscrit par l'exploitation")
    public void organisationCreee(String nom) throws Exception {
        plateforme = Personne.avecMfa(courriel("plateforme"));
        session.base().update("INSERT INTO utilisateur_portail (id, courriel, roles) VALUES (?, ?, ARRAY[?])", UUID.randomUUID(), plateforme.courriel(),
                role(portee("plateforme", true)));
        MockHttpServletResponse r = appel(post("/api/v1/organisations"), plateforme, json(Map.of("nom", nom)));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(201);
        organisation = UUID.fromString(api.corps().get("id").asString());
    }

    @Quand("la plateforme invite {string} comme premier administrateur de l'organisation")
    public void inviterAdministrateur(String nom) throws Exception {
        Personne p = personnes.computeIfAbsent(nom, n -> Personne.avecMfa(courriel(n)));
        appel(post("/api/v1/organisations/" + organisation + "/administrateurs"), plateforme, json(Map.of("courriel", p.courriel().toUpperCase(Locale.ROOT))));
    }

    @Etantdonné("la plateforme a invité {string} comme premier administrateur de l'organisation")
    public void administrateurInvite(String nom) throws Exception {
        inviterAdministrateur(nom);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(201);
    }

    @Quand("la plateforme invite un administrateur dans une organisation inconnue")
    public void organisationInconnue() throws Exception {
        appel(post("/api/v1/organisations/" + UUID.randomUUID() + "/administrateurs"), plateforme, json(Map.of("courriel", courriel("y"))));
    }

    @Quand("{string} tente d'inviter un administrateur de l'organisation")
    public void administrateurInviteAdministrateur(String nom) throws Exception {
        appel(post("/api/v1/organisations/" + organisation + "/administrateurs"), personnes.get(nom), json(Map.of("courriel", courriel("z"))));
    }

    @Quand("{string} se connecte au portail")
    public void connexion(String nom) throws Exception {
        appel(get("/api/v1/moi"), personnes.get(nom), null);
    }

    @Quand("{string} se connecte au portail sans authentification multifacteur")
    public void connexionSansMfa(String nom) throws Exception {
        appel(get("/api/v1/moi"), personnes.get(nom).avecAmr(List.of("pwd")), null);
    }

    @Quand("une personne inconnue de VinaSign se connecte au portail")
    public void inconnue() throws Exception {
        appel(get("/api/v1/moi"), Personne.avecMfa(courriel("inconnu")), null);
    }

    @Quand("quelqu'un se connecte avec le courriel de {string}, non attesté par le fournisseur")
    public void nonVerifie(String nom) throws Exception {
        appel(get("/api/v1/moi"), new Personne("sujet-" + UUID.randomUUID(), personnes.get(nom).courriel(), false, List.of("mfa")), null);
    }

    @Quand("quelqu'un d'autre se connecte avec le courriel de {string}")
    public void usurpateur(String nom) throws Exception {
        appel(get("/api/v1/moi"), Personne.avecMfa(personnes.get(nom).courriel()), null);
    }

    @Quand("{string} présente un jeton d'un autre émetteur")
    public void autreEmetteur(String nom) throws Exception {
        api.executer(get("/api/v1/moi").header("Authorization", "Bearer "
                + FournisseurIdentiteDeTest.jeton("https://autre-idp.exemple", portail.audience(), personnes.get(nom))));
    }

    @Quand("{string} présente un jeton destiné à une autre audience")
    public void autreAudience(String nom) throws Exception {
        api.executer(get("/api/v1/moi").header("Authorization", "Bearer "
                + FournisseurIdentiteDeTest.jeton(portail.emetteur(), "api://autre", personnes.get(nom))));
    }

    @Alors("{string} agit pour l'organisation avec le rôle d'administration, sous un acteur opaque")
    public void agitPourOrganisation(String nom) throws Exception {
        JsonNode moi = api.corps();
        assertThat(moi.get("organisation").asString()).isEqualTo(organisation.toString());
        assertThat(roles(moi)).containsExactly(role(portee("organisation", true)));
        assertThat(moi.get("acteur").asString()).startsWith("utilisateur:").doesNotContain(personnes.get(nom).courriel());
    }

    private static List<String> roles(JsonNode moi) {
        List<String> roles = new ArrayList<>();
        moi.get("roles").forEach(r -> roles.add(r.asString()));
        return roles;
    }

    @Alors("aucun rôle n'est accordé")
    public void aucunRole() throws Exception {
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(roles(api.corps())).isEmpty();
    }

    @Alors("{string} a le rôle de portée organisation sans exigence de MFA")
    public void roleSansMfa(String nom) throws Exception {
        connexion(nom);
        assertThat(roles(api.corps())).containsExactly(rolesSansMfa().get(0));
    }

    @Alors("{string} a désormais l'autre rôle de portée organisation sans exigence de MFA")
    public void autreRole(String nom) throws Exception {
        connexion(nom);
        assertThat(roles(api.corps())).containsExactly(rolesSansMfa().get(1));
    }

    private void inviter(String admin, String nom, String role) throws Exception {
        Personne p = personnes.computeIfAbsent(nom, n -> Personne.sansMfa(courriel(n)));
        MockHttpServletResponse r = appel(post("/api/v1/utilisateurs"), personnes.get(admin), json(Map.of("courriel", p.courriel(), "roles", List.of(role))));
        if (r.getStatus() == 201) {
            utilisateurs.put(nom, UUID.fromString(api.corps().get("id").asString()));
        }
    }

    @Quand("{string} invite {string} au rôle de portée organisation sans exigence de MFA")
    public void inviteSansMfa(String admin, String nom) throws Exception {
        inviter(admin, nom, rolesSansMfa().get(0));
    }

    @Etantdonné("{string} a invité {string} au rôle de portée organisation sans exigence de MFA")
    public void aInviteSansMfa(String admin, String nom) throws Exception {
        inviteSansMfa(admin, nom);
        assertThat(api.reponse().getStatus()).as(api.reponse().getContentAsString()).isEqualTo(201);
    }

    @Quand("{string} invite {string} à un rôle absent du référentiel")
    public void inviteRoleInconnu(String admin, String nom) throws Exception {
        inviter(admin, nom, "role-" + UUID.randomUUID());
    }

    @Quand("{string} invite une adresse qui n'est pas un courriel")
    public void inviteAdresseInvalide(String admin) throws Exception {
        appel(post("/api/v1/utilisateurs"), personnes.get(admin), json(Map.of("courriel", "pas-un-courriel", "roles", List.of(rolesSansMfa().get(0)))));
    }

    @Quand("{string} liste les utilisateurs du portail")
    public void lister(String nom) throws Exception {
        appel(get("/api/v1/utilisateurs"), personnes.get(nom), null);
    }

    @Quand("{string} liste les utilisateurs du portail sans authentification multifacteur")
    public void listerSansMfa(String nom) throws Exception {
        appel(get("/api/v1/utilisateurs"), personnes.get(nom).avecAmr(List.of("pwd")), null);
    }

    @Quand("{string} liste les utilisateurs du portail avec une clé matérielle")
    public void listerAvecCle(String nom) throws Exception {
        appel(get("/api/v1/utilisateurs"), personnes.get(nom).avecAmr(List.of("hwk")), null);
    }

    @Alors("la liste des utilisateurs ne contient que {string} et {string}")
    public void listeDeux(String un, String autre) throws Exception {
        List<String> courriels = new ArrayList<>();
        api.corps().forEach(u -> courriels.add(u.get("courriel").asString().toLowerCase(Locale.ROOT)));
        assertThat(courriels).containsExactlyInAnyOrder(personnes.get(un).courriel(), personnes.get(autre).courriel());
    }

    @Quand("{string} attribue à {string} le rôle de portée plateforme")
    public void rolePlateforme(String admin, String nom) throws Exception {
        appel(put("/api/v1/utilisateurs/" + utilisateurs.get(nom) + "/roles"), personnes.get(admin), json(Map.of("roles", List.of(role(portee("plateforme", true))))));
    }

    @Quand("{string} attribue à {string} l'autre rôle de portée organisation sans exigence de MFA")
    public void changerRole(String admin, String nom) throws Exception {
        appel(put("/api/v1/utilisateurs/" + utilisateurs.get(nom) + "/roles"), personnes.get(admin), json(Map.of("roles", List.of(rolesSansMfa().get(1)))));
    }

    @Quand("{string} modifie les rôles d'un utilisateur inconnu")
    public void utilisateurInconnu(String admin) throws Exception {
        appel(put("/api/v1/utilisateurs/" + UUID.randomUUID() + "/roles"), personnes.get(admin), json(Map.of("roles", List.of(rolesSansMfa().get(0)))));
    }

    @Quand("{string} désactive {string}")
    public void desactiver(String admin, String nom) throws Exception {
        appel(post("/api/v1/utilisateurs/" + utilisateurs.get(nom) + "/desactivation"), personnes.get(admin), null);
    }

    @Alors("l'invitation, le changement de rôle et la désactivation de {string} sont consignés au journal d'audit, dans cet ordre")
    public void audit(String nom) {
        assertThat(session.base().queryForList("SELECT action FROM journal_audit WHERE cible = ? ORDER BY survenu_le", String.class,
                utilisateurs.get(nom).toString())).containsExactly("utilisateur-invite", "roles-utilisateur-modifies", "utilisateur-desactive");
    }

    @Quand("la plateforme suspend l'organisation")
    public void suspendre() throws Exception {
        MockHttpServletResponse r = appel(post("/api/v1/organisations/" + organisation + "/suspension"), plateforme, null);
        assertThat(r.getStatus()).isEqualTo(200);
    }
}
