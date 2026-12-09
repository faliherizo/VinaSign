package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.ArchiveCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatRevoque;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiqueCrl;

class PublierCrlTest {

    private static final Instant T0 = Instant.parse("2027-01-01T00:00:00Z");
    private static final PolitiqueCrl CADENCE = new PolitiqueCrl(Duration.ofHours(12), Duration.ofDays(7));
    private static final CertificatRevoque REVOQUE = new CertificatRevoque(BigInteger.TWO, T0.minusSeconds(60), 1);

    private final Map<String, List<CrlPubliee>> publiees = new HashMap<>();
    private final List<String> evenements = new ArrayList<>();
    private boolean devancee;
    private int devanceesRestantes;

    private final ArchiveCrl archive = new ArchiveCrl() {
        @Override
        public Optional<CrlPubliee> derniere(String autorite) {
            List<CrlPubliee> crl = publiees.getOrDefault(autorite, List.of());
            return crl.isEmpty() ? Optional.empty() : Optional.of(crl.get(crl.size() - 1));
        }

        @Override
        public void enregistrer(String autorite, CrlPubliee crl, byte[] der) {
            if (devancee) {
                throw new NumeroCrlPris(autorite, crl.numero(), null);
            }
            if (devanceesRestantes > 0) {
                devanceesRestantes--;
                publiees.computeIfAbsent(autorite, a -> new ArrayList<>()).add(crl);
                throw new NumeroCrlPris(autorite, crl.numero(), null);
            }
            evenements.add("archivée " + autorite + " " + crl.numero() + " " + der.length);
            publiees.computeIfAbsent(autorite, a -> new ArrayList<>()).add(crl);
        }

        @Override
        public Optional<byte[]> courante(String autorite) {
            return derniere(autorite).map(crl -> new byte[] { (byte) crl.numero() });
        }
    };

    private PublierCrl publier(Instant maintenant) {
        return new PublierCrl(Map.of("signatures", CADENCE, "infrastructure", CADENCE), archive,
                (autorite, crl, revoques) -> {
                    evenements.add("signée " + autorite + " " + crl.numero() + " " + revoques);
                    return new byte[3];
                },
                new PublierCrl.Sources((autorite, instant) -> instant.equals(maintenant) ? List.of(REVOQUE) : List.of(),
                        (autorite, crl) -> evenements.add("journal " + autorite + " " + crl.numero()),
                        Clock.fixed(maintenant, ZoneOffset.UTC)));
    }

    @Test
    void une_crl_due_est_signee_avec_les_revocations_du_moment_archivee_puis_journalisee() {
        assertThat(publier(T0).publierSiNecessaire("signatures")).hasValue(new CrlPubliee(1, T0, T0.plus(Duration.ofDays(7))));
        assertThat(evenements).containsExactly("signée signatures 1 [" + REVOQUE + "]", "archivée signatures 1 3",
                "journal signatures 1");
    }

    @Test
    void rien_n_est_signe_avant_l_echeance_et_le_numero_suit_ensuite() {
        publier(T0).publierSiNecessaire("signatures");
        evenements.clear();
        assertThat(publier(T0.plus(Duration.ofHours(11))).publierSiNecessaire("signatures")).isEmpty();
        assertThat(evenements).isEmpty();
        assertThat(publier(T0.plus(Duration.ofHours(12))).publierSiNecessaire("signatures").orElseThrow().numero()).isEqualTo(2);
    }

    @Test
    void une_instance_devancee_s_efface_sans_journaliser() {
        devancee = true;
        assertThat(publier(T0).publierSiNecessaire("signatures")).isEmpty();
        assertThat(evenements).containsExactly("signée signatures 1 [" + REVOQUE + "]");
    }

    @Test
    void tout_publier_traite_chaque_ac_dans_l_ordre_de_son_code() {
        publier(T0).publierSiNecessaire("signatures");
        evenements.clear();
        assertThat(publier(T0.plusSeconds(1)).publierTout()).extracting(CrlPubliee::numero).containsExactly(1L);
        assertThat(evenements).containsExactly("signée infrastructure 1 [" + REVOQUE + "]", "archivée infrastructure 1 3",
                "journal infrastructure 1");
        assertThat(new LireCrl(archive).courante("infrastructure")).hasValueSatisfying(der -> assertThat(der).containsExactly(1));
    }

    @Test
    void une_ac_sans_politique_est_refusee() {
        assertThatThrownBy(() -> publier(T0).publierSiNecessaire("racine")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("« racine »");
    }

    @Test
    void les_sources_sont_toutes_exigees() {
        Clock horloge = Clock.systemUTC();
        assertThatThrownBy(() -> new PublierCrl.Sources(null, (a, c) -> { }, horloge)).hasMessageContaining("registre");
        assertThatThrownBy(() -> new PublierCrl.Sources((a, i) -> List.of(), null, horloge)).hasMessageContaining("journal");
        assertThatThrownBy(() -> new PublierCrl.Sources((a, i) -> List.of(), (a, c) -> { }, null)).hasMessageContaining("horloge");
    }

    @Test
    void une_crl_d_urgence_parait_sans_attendre_la_periode_au_numero_suivant() {
        publier(T0).publierSiNecessaire("signatures");
        evenements.clear();
        Instant t = T0.plusSeconds(60);
        assertThat(publier(t).publierEnUrgence("signatures")).hasValue(new CrlPubliee(2, t, t.plus(Duration.ofDays(7))));
        assertThat(evenements).containsExactly("signée signatures 2 [" + REVOQUE + "]", "archivée signatures 2 3", "journal signatures 2");
        assertThat(publier(T0).publierEnUrgence("infrastructure").orElseThrow().numero()).as("première CRL de l'AC").isEqualTo(1);
    }

    @Test
    void une_crl_d_urgence_devancee_est_reprise_au_numero_suivant_puis_abandonnee_apres_trois_essais() {
        devanceesRestantes = 2;
        assertThat(publier(T0).publierEnUrgence("signatures").orElseThrow().numero()).isEqualTo(3);
        assertThat(evenements).containsExactly("signée signatures 1 [" + REVOQUE + "]", "signée signatures 2 [" + REVOQUE + "]",
                "signée signatures 3 [" + REVOQUE + "]", "archivée signatures 3 3", "journal signatures 3");
        devanceesRestantes = 3;
        assertThatThrownBy(() -> publier(T0).publierEnUrgence("signatures")).isInstanceOf(IllegalStateException.class)
                .hasMessage("CRL d'urgence de l'AC « signatures » devancée 3 fois.");
        assertThat(PublierCrl.ESSAIS_URGENCE).isEqualTo(3);
    }

    @Test
    void une_horloge_revenue_avant_la_derniere_crl_suspend_l_urgence() {
        publier(T0).publierSiNecessaire("signatures");
        evenements.clear();
        assertThat(publier(T0.minusSeconds(1)).publierEnUrgence("signatures")).isEmpty();
        assertThat(evenements).isEmpty();
        assertThatThrownBy(() -> publier(T0).publierEnUrgence("racine")).isInstanceOf(IllegalArgumentException.class);
    }
}
