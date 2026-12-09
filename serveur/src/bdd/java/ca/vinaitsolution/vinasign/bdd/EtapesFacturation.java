package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.facturation.StripeDeTest;
import com.fasterxml.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

/**
 * Abonnement payé chez un prestataire de paiement d'essai (faux Stripe local) : pages hébergées rendues par lui, événements
 * signés de son secret comme le ferait Stripe. Le prix de chaque plan payant est une configuration de la plateforme.
 */
public class EtapesFacturation {

    /** Identifiant de prix chez le prestataire, par code de plan (configuration de la plateforme, comme en exploitation). */
    static final Map<String, String> PRIX = Map.of("professionnel", "price_pro", "entreprise", "price_ent");

    /** Prestataire de paiement d'essai. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Prestataire {

        static final StripeDeTest STRIPE = demarrer();

        private static StripeDeTest demarrer() {
            try {
                return new StripeDeTest();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        @Bean
        org.springframework.test.context.DynamicPropertyRegistrar bddPrestatairePaiement() {
            return r -> {
                r.add("vinasign.paiement.prestataire", () -> "stripe");
                r.add("vinasign.paiement.url-api", STRIPE::url);
                r.add("vinasign.paiement.cle-secrete", () -> "sk_test_" + UUID.randomUUID());
                r.add("vinasign.paiement.secret-webhook", () -> StripeDeTest.SECRET_WEBHOOK);
                PRIX.forEach((plan, prix) -> r.add("vinasign.paiement.prix." + plan, () -> prix));
            };
        }
    }

    @Autowired
    Api api;

    @Autowired
    com.fasterxml.jackson.databind.ObjectMapper json;

    @Autowired
    org.springframework.test.web.servlet.MockMvc mvc;

    @Autowired
    EtapesSession session;

    private String planInitial;
    private String client;
    private String abonnement;
    private String dernierEvenement;

    private JwtRequestPostProcessor administrateur() {
        UUID org = session.application().organisation();
        return jwt().jwt(j -> j.subject("admin-" + org).claim("org", org.toString())).authorities(new SimpleGrantedAuthority("ROLE_administrateur-organisation"));
    }

    private String plan() {
        return session.base().queryForObject("SELECT plan FROM organisation WHERE id = ?", String.class, session.application().organisation());
    }

    private JsonNode situation() throws Exception {
        MockHttpServletResponse r = api.executer(get("/api/v1/billing").with(administrateur()));
        assertThat(r.getStatus()).as(r.getContentAsString()).isEqualTo(200);
        return api.corps();
    }

    private MockHttpServletResponse evenement(String corps) throws Exception {
        dernierEvenement = corps;
        return api.executer(post("/api/v1/billing/events").contentType(MediaType.APPLICATION_JSON).content(corps)
                .header("Stripe-Signature", StripeDeTest.signer(corps, Instant.now().getEpochSecond())));
    }

    private String objet(String type, String objet) {
        return "{\"id\":\"evt_" + UUID.randomUUID() + "\",\"type\":\"" + type + "\",\"data\":{\"object\":" + objet + "}}";
    }

    @Etantdonné("l'organisation de l'application d'envoi n'a encore aucun plan payé")
    public void aucunPlanPaye() throws Exception {
        planInitial = plan();
        assertThat(situation().hasNonNull("plan")).isFalse();
    }

    @Quand("son administrateur part payer le plan {string}")
    public void payer(String plan) throws Exception {
        api.executer(post("/api/v1/billing/checkout").with(administrateur()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("plan", session.code("plan", plan), "langue", session.code("langue", "fr")))));
    }

    @Quand("son administrateur part payer un plan absent du référentiel")
    public void payerInconnu() throws Exception {
        api.executer(post("/api/v1/billing/checkout").with(administrateur()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"plan\":\"plan-" + UUID.randomUUID() + "\"}"));
    }

    @Alors("il est envoyé sur la page de paiement hébergée du prestataire")
    public void pagePaiement() throws Exception {
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(api.corps().get("url").asText()).endsWith("/v1/checkout/sessions");
    }

    @Quand("son administrateur demande à gérer son abonnement chez le prestataire")
    public void gerer() throws Exception {
        api.executer(post("/api/v1/billing/portal").with(administrateur()));
    }

    @Alors("il est envoyé sur le portail de gestion hébergé du prestataire")
    public void portail() throws Exception {
        assertThat(api.reponse().getStatus()).isEqualTo(200);
        assertThat(api.corps().get("url").asText()).endsWith("/v1/billing_portal/sessions");
    }

    @Quand("le prestataire confirme le paiement du plan {string}")
    public void confirme(String plan) throws Exception {
        client = "cus_" + UUID.randomUUID();
        abonnement = "sub_" + UUID.randomUUID();
        evenement(objet("checkout.session.completed", "{\"client_reference_id\":\"" + session.application().organisation() + "\",\"customer\":\""
                + client + "\",\"subscription\":\"" + abonnement + "\",\"metadata\":{\"plan\":\"" + session.code("plan", plan) + "\"}}"));
    }

    @Quand("le prestataire livre une seconde fois le même événement")
    public void relivre() throws Exception {
        evenement(dernierEvenement);
    }

    @Alors("l'organisation est au plan {string} et son abonnement est {string}")
    public void auPlan(String plan, String etat) throws Exception {
        assertThat(plan()).isEqualTo(session.code("plan", plan));
        assertThat(situation().get("etat").asText()).isEqualTo(session.code("etat-abonnement", etat));
    }

    @Quand("le prestataire signale une facture payée")
    public void facturePayee() throws Exception {
        evenement(objet("invoice.paid", "{\"id\":\"in_" + UUID.randomUUID() + "\",\"customer\":\"" + client
                + "\",\"number\":\"F-001\",\"amount_paid\":4900,\"currency\":\"cad\",\"hosted_invoice_url\":\"https://facture.exemple\"}"));
    }

    @Alors("la facture figure, avec son montant, dans la situation de l'organisation")
    public void factureVisible() throws Exception {
        JsonNode factures = situation().get("factures");
        assertThat(factures).hasSize(1);
        assertThat(factures.get(0).get("montant").asLong()).isEqualTo(4900);
    }

    @Quand("le prestataire signale le passage au prix du plan {string}")
    public void changementDePrix(String plan) throws Exception {
        evenement(objet("customer.subscription.updated", "{\"id\":\"" + abonnement + "\",\"customer\":\"" + client
                + "\",\"status\":\"active\",\"items\":{\"data\":[{\"price\":{\"id\":\"" + PRIX.get(session.code("plan", plan)) + "\"}}]}}"));
    }

    @Quand("le prestataire signale la fin de l'abonnement")
    public void fin() throws Exception {
        evenement(objet("customer.subscription.deleted", "{\"id\":\"" + abonnement + "\",\"customer\":\"" + client + "\",\"status\":\"canceled\"}"));
    }

    @Alors("l'organisation revient à son plan d'origine et son abonnement est {string}")
    public void planOrigine(String etat) throws Exception {
        assertThat(plan()).isEqualTo(planInitial);
        assertThat(situation().get("etat").asText()).isEqualTo(session.code("etat-abonnement", etat));
    }

    @Quand("un événement de paiement arrive avec une signature invalide")
    public void nonSigne() throws Exception {
        api.executer(post("/api/v1/billing/events").contentType(MediaType.APPLICATION_JSON).content(objet("invoice.paid", "{}"))
                .header("Stripe-Signature", "t=1,v1=" + "0".repeat(64)));
    }

    @Quand("le prestataire signale une facture d'un client inconnu")
    public void clientInconnu() throws Exception {
        evenement(objet("invoice.paid", "{\"customer\":\"inconnu-" + UUID.randomUUID() + "\"}"));
    }

    @Quand("une application de l'organisation consulte sa facturation")
    public void application() throws Exception {
        api.executer(get("/api/v1/billing").with(session.jetonApplication()));
    }

    @Alors("chaque état de la machine d'abonnement a son libellé au référentiel")
    public void libelles() throws Exception {
        java.util.Set<String> codes = new java.util.HashSet<>();
        session.valeurs("etat-abonnement").forEach(v -> codes.add(v.get("code").asText()));
        for (ca.vinaitsolution.vinasign.facturation.domain.EtatAbonnement e : ca.vinaitsolution.vinasign.facturation.domain.EtatAbonnement.values()) {
            assertThat(codes).contains(e.code());
        }
    }
}
