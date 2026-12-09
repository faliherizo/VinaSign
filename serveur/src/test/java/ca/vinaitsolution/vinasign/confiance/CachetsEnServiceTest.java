package ca.vinaitsolution.vinasign.confiance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ca.vinaitsolution.vinasign.commun.application.port.CachetsEmis;
import ca.vinaitsolution.vinasign.commun.domain.IdentifiantOrganisation;
import ca.vinaitsolution.vinasign.confiance.application.CachetsEnService;
import ca.vinaitsolution.vinasign.confiance.application.port.CachetsOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CachetOrganisation;
import ca.vinaitsolution.vinasign.confiance.domain.CertificatCachet;
import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** VS-171 : la signature emploie le cachet en service de l'organisation, celui qui expire le plus tard. */
class CachetsEnServiceTest {

    private static final Instant T = Instant.parse("2027-03-01T12:00:00Z");
    private static final IdentifiantOrganisation ORG = new IdentifiantOrganisation(UUID.randomUUID());
    private static final X509Certificate AUTORITE = Certificats.autorite();

    private final CachetsOrganisation cachets = mock(CachetsOrganisation.class);
    private final List<String> signees = new ArrayList<>();
    private final CachetsEnService service = new CachetsEnService(cachets, (etiquette, sha256) -> {
        signees.add(etiquette);
        return new byte[] {9};
    }, List.of(AUTORITE), Clock.fixed(T, ZoneOffset.UTC));

    private static CachetOrganisation emis(X509Certificate certificat, Instant expireLe) throws Exception {
        return CachetOrganisation.demander(UUID.randomUUID(), new CachetOrganisation.Origine(ORG, "CN=Nord", "admin-1", T.minus(Duration.ofDays(400))))
                .deposer(UUID.randomUUID()).emettre(new CertificatCachet("1f", certificat.getEncoded(), expireLe));
    }

    private static X509Certificate nouveau() {
        return Certificats.pour(Certificats.paire("EC").getPublic());
    }

    @Test
    void sans_cachet_emis_l_organisation_n_a_pas_de_cachet_propre() {
        when(cachets.emisDe(ORG)).thenReturn(List.of());
        assertThat(service.de(ORG)).isEmpty();
    }

    @Test
    void un_cachet_expire_n_est_plus_en_service_meme_a_l_instant_exact_de_son_echeance() throws Exception {
        when(cachets.emisDe(ORG)).thenReturn(List.of(emis(nouveau(), T), emis(nouveau(), T.minusSeconds(1))));
        assertThat(service.de(ORG)).isEmpty();
    }

    @Test
    void pendant_un_renouvellement_le_cachet_qui_expire_le_plus_tard_prend_la_releve() throws Exception {
        X509Certificate ancien = nouveau();
        X509Certificate suivant = nouveau();
        CachetOrganisation relais = emis(suivant, T.plus(Duration.ofDays(400)));
        when(cachets.emisDe(ORG)).thenReturn(List.of(emis(ancien, T.plus(Duration.ofDays(5))), relais));

        CachetsEmis.CachetEmis cachet = service.de(ORG).orElseThrow();

        assertThat(cachet.chaine()).containsExactly(suivant, AUTORITE);
        assertThat(cachet.signerEmpreinte(new byte[32])).containsExactly(9);
        assertThat(signees).containsExactly(relais.etiquette());
    }

    @Test
    void seule_une_empreinte_sha256_est_signee() throws Exception {
        when(cachets.emisDe(ORG)).thenReturn(List.of(emis(nouveau(), T.plus(Duration.ofDays(1)))));
        CachetsEmis.CachetEmis cachet = service.de(ORG).orElseThrow();
        assertThrows(IllegalArgumentException.class, () -> cachet.signerEmpreinte(new byte[31]));
        assertThrows(IllegalArgumentException.class, () -> cachet.signerEmpreinte(null));
        assertThat(signees).isEmpty();
    }

    @Test
    void un_certificat_illisible_est_signale_avec_son_numero() {
        CachetOrganisation casse = CachetOrganisation.demander(UUID.randomUUID(), new CachetOrganisation.Origine(ORG, "CN=Nord", "admin-1", T))
                .deposer(UUID.randomUUID()).emettre(new CertificatCachet("2a", new byte[] {1, 2, 3}, T.plus(Duration.ofDays(1))));
        when(cachets.emisDe(ORG)).thenReturn(List.of(casse));
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> service.de(ORG));
        assertThat(e.getMessage()).contains("n° 2a");
    }
}
