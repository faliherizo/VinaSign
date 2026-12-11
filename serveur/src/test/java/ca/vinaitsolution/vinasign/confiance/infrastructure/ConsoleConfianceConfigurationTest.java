package ca.vinaitsolution.vinasign.confiance.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import ca.vinaitsolution.vinasign.confiance.infrastructure.ConsoleConfianceConfiguration.ClientsConfiance;
import ca.vinaitsolution.vinasign.confiance.infrastructure.ConsoleConfianceConfiguration.ConsoleProprietes;
import ca.vinaitsolution.vinasign.confiance.infrastructure.ConsoleConfianceConfiguration.ConsoleProprietes.Site;
import ca.vinaitsolution.vinasign.commun.application.port.ActeurCourant;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.ExploitationConfiance;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.OperateurCourant;
import ca.vinaitsolution.vinasign.confiance.application.exploitation.SupervisionSite;
import ca.vinaitsolution.vinasign.confiance.infrastructure.jdbc.AnnuaireOperateursJdbc;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ssl.DefaultSslBundleRegistry;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.SslStoreBundle;
import org.springframework.web.client.RestClient;

/** VS-ADR-016 — la console ne démarre qu'avec des sites désignés sans ambiguïté ; le premier sert les décisions. */
class ConsoleConfianceConfigurationTest {

    @Test
    void sans_site_ou_avec_deux_sites_du_meme_code_la_configuration_est_refusee() {
        assertThrows(IllegalArgumentException.class, () -> new ConsoleProprietes("p", null, null));
        assertThrows(IllegalArgumentException.class, () -> new ConsoleProprietes("p", List.of(), null));
        assertThrows(IllegalArgumentException.class,
                () -> new ConsoleProprietes("p", List.of(new Site("a", "https://a"), new Site("a", "https://b")), null));
        assertThat(new ConsoleProprietes("p", List.of(new Site("a", "https://a")), null).referentiels()).isEmpty();
    }

    @Test
    void chaque_site_recoit_son_client_mtls_dans_l_ordre_et_le_premier_est_primaire() {
        DefaultSslBundleRegistry paquets = new DefaultSslBundleRegistry("confiance-interne", SslBundle.of(SslStoreBundle.NONE));
        ConsoleProprietes p = new ConsoleProprietes("confiance-interne",
                List.of(new Site("b", "https://b.interne"), new Site("a", "https://a.interne")), Set.of("motif-revocation"));
        ClientsConfiance clients = new ConsoleConfianceConfiguration().clientsConfiance(p, RestClient.builder(), paquets);

        assertThat(clients.sites()).containsOnlyKeys("b", "a");
        assertThat(clients.sites().keySet()).containsExactly("b", "a");
        assertThat(clients.primaire()).isSameAs(clients.sites().get("b"));
        assertThat(clients.referentiels()).containsExactly("motif-revocation");
    }

    @Test
    void l_exploitation_cablee_supervise_chaque_site_dans_l_ordre_et_dit_celui_qui_ne_repond_pas() {
        DefaultSslBundleRegistry paquets = new DefaultSslBundleRegistry("confiance-interne", SslBundle.of(SslStoreBundle.NONE));
        ConsoleConfianceConfiguration configuration = new ConsoleConfianceConfiguration();
        ConsoleProprietes p = new ConsoleProprietes("confiance-interne",
                List.of(new Site("b", "http://127.0.0.1:1"), new Site("a", "http://127.0.0.1:1")), Set.of());
        Clock horloge = Clock.fixed(Instant.parse("2027-03-10T05:00:00Z"), ZoneOffset.UTC);
        AnnuaireOperateursJdbc annuaire = configuration.annuaireOperateurs(mock(JdbcClient.class), horloge);
        OperateurCourant operateur = configuration.operateurCourant(mock(ActeurCourant.class), annuaire);

        ExploitationConfiance exploitation = configuration.exploitationConfiance(
                configuration.clientsConfiance(p, RestClient.builder(), paquets), annuaire, operateur, horloge);

        assertThat(exploitation.superviser().sites()).extracting(SupervisionSite::site, SupervisionSite::joignable)
                .containsExactly(tuple("b", false), tuple("a", false));
    }
}
