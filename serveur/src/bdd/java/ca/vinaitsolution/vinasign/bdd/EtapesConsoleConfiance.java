package ca.vinaitsolution.vinasign.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.confiance.application.IdentifiantOperateur;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.CertificatEmis;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ConsulterJournalConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.DeciderRevocation;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.DemanderRevocation;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.EntreeJournal;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ExploitationConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.LireReferentielsConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OperateurCourant;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OuvrirIncidentConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SuivreIncidentsConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SuivreRevocations;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SuperviserConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite;
import ca.vinaitsolution.vinasign.confiance.exploitation.ServicesConfianceEnMemoire;
import ca.vinaitsolution.vinasign.confiance.infrastructure.jdbc.AnnuaireOperateursJdbc;
import ca.vinaitsolution.vinasign.confiance.infrastructure.securite.ProfilActeurJeton;
import io.cucumber.java.Before;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import tools.jackson.databind.JsonNode;

/**
 * Console de la confiance (VS-ADR-016) : SuperviserConfiance, DemanderRevocation, DeciderRevocation, SuivreRevocations,
 * ConsulterJournalConfiance. Les services de confiance sont tenus en mémoire avec la règle des deux personnes (le relais
 * mTLS a ses propres essais) ; l'annuaire des opérateurs est la vraie table.
 */
public class EtapesConsoleConfiance {

    private static final String CONSOLE = "/api/v1/platform/trust";

    /** Console raccordée à des services de confiance en mémoire, remis à neuf avant chaque scénario. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Console {

        static final ServicesConfianceEnMemoire SERVICES = new ServicesConfianceEnMemoire();

        @Bean
        ExploitationConfiance exploitationConfianceDEssai(ActeurCourant acteur, JdbcClient jdbc, Clock horloge) {
            ServicesConfianceEnMemoire s = SERVICES;
            AnnuaireOperateursJdbc annuaire = new AnnuaireOperateursJdbc(jdbc, horloge);
            OperateurCourant operateur = new OperateurCourant(acteur, new ProfilActeurJeton(), annuaire);
            return new ExploitationConfiance(new SuperviserConfiance(s), new SuivreRevocations(new SuivreRevocations.Services(s, s, annuaire), operateur),
                    new DemanderRevocation(s, operateur), new DeciderRevocation(s, operateur), new ConsulterJournalConfiance(s, annuaire),
                    new LireReferentielsConfiance(s, Set.of("motif-revocation", "etat-service-confiance", "type-operation-confiance")),
                    new OuvrirIncidentConfiance(s, operateur), new SuivreIncidentsConfiance(s, annuaire, operateur));
        }
    }

    @Autowired
    Api api;

    private final Map<String, JwtRequestPostProcessor> personnes = new HashMap<>();
    private final Map<String, String> identifiants = new HashMap<>();
    private String revocation;
    private String cite;
    private byte[] export = new byte[0];

    @Before
    public void servicesNeufs() {
        Console.SERVICES.operations.clear();
        Console.SERVICES.certificats.clear();
        Console.SERVICES.journal.clear();
        Console.SERVICES.sites.clear();
        Console.SERVICES.incidents.clear();
    }

    private JwtRequestPostProcessor personne(String nom) {
        return personnes.computeIfAbsent(nom, n -> {
            throw new IllegalStateException("Personne inconnue du scénario : " + n);
        });
    }

    @Etantdonné("{string} est {word} de la plateforme")
    public void estDeLaPlateforme(String nom, String role) {
        String sujet = "bdd-" + nom.toLowerCase().replace(' ', '-') + "-" + Integer.toHexString(System.identityHashCode(this));
        identifiants.put(nom, IdentifiantOperateur.de(sujet));
        personnes.put(nom, jwt().jwt(j -> j.subject(sujet).claim("name", nom)).authorities(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    @Etantdonné("le certificat {string} de l'autorité {string} est émis pour {string}")
    public void certificatEmis(String numero, String autorite, String titulaire) {
        Console.SERVICES.certificats.add(new CertificatEmis(autorite, numero, "cachet-organisation", ServicesConfianceEnMemoire.LE,
                ServicesConfianceEnMemoire.LE.plusSeconds(86_400L * 365), "valide", null, null, titulaire));
    }

    @Etantdonné("le site {string} des services de confiance ne répond pas")
    public void siteMuet(String site) {
        Console.SERVICES.sites.add(SupervisionSite.injoignable(site, ServicesConfianceEnMemoire.LE));
    }

    @Quand("le journal de la confiance consigne {string} par l'identifiant de {string}")
    public void journal(String operation, String nom) {
        cite = identifiants.get(nom);
        Console.SERVICES.journal.add(new EntreeJournal(Console.SERVICES.journal.size() + 1L, "2027-03-10T05:00:00Z", operation, cite,
                "signatures.4f2a91", Map.of(), "00", "ab".repeat(32)));
    }

    @Quand("{string} demande la révocation du certificat {string} de {string} pour le motif {string}")
    public void demander(String nom, String numero, String autorite, String motif) throws Exception {
        api.executer(post(CONSOLE + "/revocations").with(personne(nom)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"autorite\":\"" + autorite + "\",\"numero\":\"" + numero + "\",\"motif\":\"" + motif + "\"}"));
        if (api.reponse().getStatus() == 201) {
            revocation = api.corps().get("operation").get("id").asString();
        }
    }

    @Quand("{string} confirme cette révocation")
    public void confirmer(String nom) throws Exception {
        api.executer(post(CONSOLE + "/revocations/" + revocation + "/confirmation").with(personne(nom)));
    }

    @Quand("{string} rejette cette révocation")
    public void rejeter(String nom) throws Exception {
        api.executer(post(CONSOLE + "/revocations/" + revocation + "/rejection").with(personne(nom)));
    }

    @Quand("{string} consulte les révocations à confirmer")
    public void enAttente(String nom) throws Exception {
        api.executer(get(CONSOLE + "/revocations").with(personne(nom)));
    }

    @Quand("{string} ouvre un incident de cause {string} sur le site {string}")
    public void ouvrirIncident(String nom, String cause, String site) throws Exception {
        api.executer(post(CONSOLE + "/incidents").with(personne(nom)).contentType(MediaType.APPLICATION_JSON)
                .content(api.json().writeValueAsString(Map.of("cause", cause, "site", site, "description", "Constat de l'officier de garde."))));
    }

    @Quand("{string} consulte les incidents ouverts")
    public void incidents(String nom) throws Exception {
        api.executer(get(CONSOLE + "/incidents").with(personne(nom)));
    }

    @Alors("l'incident est ouvert par {string} et indique une procédure du plan de compromission")
    public void incidentOuvert(String nom) throws Exception {
        JsonNode i = api.corps();
        assertThat(i.get("declarantNom").asString()).isEqualTo(nom);
        assertThat(i.get("ouvertParMoi").asBoolean()).isTrue();
        assertThat(i.get("incident").get("declarant").asString()).isEqualTo(identifiants.get(nom));
        assertThat(i.get("incident").get("procedure").get("adresse").asString()).contains("#procedure-");
    }

    @Alors("un incident ouvert par {string} est listé")
    public void incidentListe(String nom) throws Exception {
        assertThat(api.corps()).anySatisfy(i -> {
            assertThat(i.get("declarantNom").asString()).isEqualTo(nom);
            assertThat(i.get("ouvertParMoi").asBoolean()).isFalse();
        });
    }

    @Quand("{string} consulte la supervision de la confiance")
    public void supervision(String nom) throws Exception {
        api.executer(get(CONSOLE + "/supervision").with(personne(nom)));
    }

    @Quand("{string} consulte le journal de la confiance")
    public void consulterJournal(String nom) throws Exception {
        api.executer(get(CONSOLE + "/journal").with(personne(nom)));
    }

    @Quand("{string} exporte le journal de la confiance")
    public void exporterJournal(String nom) throws Exception {
        api.executer(get(CONSOLE + "/journal/export").with(personne(nom)));
        export = api.reponse().getContentAsByteArray();
    }

    @Quand("{string} dépose cet export pour vérification")
    public void deposerExport(String nom) throws Exception {
        deposer(nom, export);
    }

    @Quand("{string} dépose un export vide pour vérification")
    public void deposerExportVide(String nom) throws Exception {
        deposer(nom, new byte[0]);
    }

    private void deposer(String nom, byte[] corps) throws Exception {
        api.executer(post(CONSOLE + "/journal/export/verification").with(personne(nom)).contentType(MediaType.APPLICATION_JSON).content(corps));
    }

    @Alors("l'export est au format {string}")
    public void formatExport(String format) throws Exception {
        assertThat(api.corps().get("format").asString()).isEqualTo(format);
    }

    @Alors("le verdict de l'export est {string}")
    public void verdictExport(String verdict) throws Exception {
        assertThat(api.corps().get("verdict").asString()).isEqualTo(verdict);
    }

    @Alors("la révocation est {string}, demandée par {string}")
    public void etat(String etat, String nom) throws Exception {
        JsonNode r = api.corps();
        assertThat(r.get("operation").get("etat").asString()).isEqualTo(etat);
        assertThat(r.get("proposeurNom").asString()).isEqualTo(nom);
    }

    @Alors("la révocation est confirmée par {string}")
    public void confirmeePar(String nom) throws Exception {
        assertThat(api.corps().get("operation").get("etat").asString()).isEqualTo("approuvee");
        assertThat(api.corps().get("decideurNom").asString()).isEqualTo(nom);
    }

    @Alors("une révocation demandée par {string} attend une seconde personne")
    public void attend(String nom) throws Exception {
        assertThat(api.corps()).anySatisfy(r -> {
            assertThat(r.get("proposeurNom").asString()).isEqualTo(nom);
            assertThat(r.get("demandeeParMoi").asBoolean()).isFalse();
        });
    }

    @Alors("le site {string} est signalé injoignable")
    public void injoignable(String site) throws Exception {
        assertThat(api.corps()).anySatisfy(s -> {
            assertThat(s.get("site").asString()).isEqualTo(site);
            assertThat(s.get("joignable").asBoolean()).isFalse();
        });
    }

    @Alors("le journal cite cette personne sous le nom {string}")
    public void cite(String nom) throws Exception {
        JsonNode j = api.corps();
        assertThat(j.get("page").get("entrees").get(0).get("acteur").asString()).isEqualTo(cite);
        assertThat(j.get("acteurs").path(cite).asString("")).isEqualTo(nom);
    }
}
