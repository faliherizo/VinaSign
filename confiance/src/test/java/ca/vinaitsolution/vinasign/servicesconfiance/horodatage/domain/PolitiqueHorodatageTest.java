package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PolitiqueHorodatageTest {

    static final String SHA256 = "2.16.840.1.101.3.4.2.1";
    static final String SHA384 = "2.16.840.1.101.3.4.2.2";
    static final String SHA512 = "2.16.840.1.101.3.4.2.3";
    static final String SHA1 = "1.3.14.3.2.26";
    static final String OID = "1.3.6.1.4.1.32473.1.2";
    static final Instant T = Instant.parse("2026-12-05T12:00:00.123Z");

    private final PolitiqueHorodatage politique = new PolitiqueHorodatage(OID, Set.of(SHA256, SHA384), Duration.ofSeconds(1),
            Duration.ofMillis(100), false);

    private static DemandeHorodatage demande(String algorithme, int longueur) {
        return new DemandeHorodatage(algorithme, new byte[longueur], Optional.of(BigInteger.TEN), true, Optional.empty(), false);
    }

    private static MesureHorloge ecart(long ms) {
        return new MesureHorloge(T, Optional.of(Duration.ofMillis(ms)));
    }

    @Test
    void une_demande_conforme_dans_la_tolerance_est_emise_a_l_instant_mesure() {
        assertThat(politique.decider(demande(SHA256, 32), ecart(100))).isEqualTo(new Decision.Emettre(T));
        assertThat(politique.decider(demande(SHA384, 48), ecart(-100))).isEqualTo(new Decision.Emettre(T));
    }

    @Test
    void au_dela_de_la_tolerance_la_tsa_refuse_d_emettre() {
        assertThat(politique.decider(demande(SHA256, 32), ecart(101))).isEqualTo(new Decision.Refuser(MotifRefus.TEMPS_INDISPONIBLE));
        assertThat(politique.decider(demande(SHA256, 32), ecart(-101))).isEqualTo(new Decision.Refuser(MotifRefus.TEMPS_INDISPONIBLE));
    }

    @Test
    void une_horloge_non_surveillee_est_refusee_sauf_en_laboratoire() {
        MesureHorloge inconnue = new MesureHorloge(T, Optional.empty());
        assertThat(politique.decider(demande(SHA256, 32), inconnue)).isEqualTo(new Decision.Refuser(MotifRefus.TEMPS_INDISPONIBLE));
        PolitiqueHorodatage laboratoire = new PolitiqueHorodatage(OID, Set.of(SHA256), Duration.ofSeconds(1), Duration.ofMillis(100), true);
        assertThat(laboratoire.decider(demande(SHA256, 32), inconnue)).isEqualTo(new Decision.Emettre(T));
        assertThat(laboratoire.decider(demande(SHA256, 32), ecart(500))).isEqualTo(new Decision.Refuser(MotifRefus.TEMPS_INDISPONIBLE));
    }

    @Test
    void sha1_et_un_sha2_non_configure_sont_refuses_badAlg() {
        assertThat(politique.decider(demande(SHA1, 20), ecart(0))).isEqualTo(new Decision.Refuser(MotifRefus.ALGORITHME_REFUSE));
        assertThat(politique.decider(demande(SHA512, 64), ecart(0))).isEqualTo(new Decision.Refuser(MotifRefus.ALGORITHME_REFUSE));
    }

    @Test
    void une_empreinte_de_mauvaise_longueur_est_une_demande_malformee() {
        assertThat(politique.decider(demande(SHA256, 31), ecart(0))).isEqualTo(new Decision.Refuser(MotifRefus.DEMANDE_MALFORMEE));
    }

    @Test
    void une_politique_demandee_doit_etre_la_notre() {
        var autre = new DemandeHorodatage(SHA256, new byte[32], Optional.empty(), false, Optional.of("1.2.3"), false);
        var notre = new DemandeHorodatage(SHA256, new byte[32], Optional.empty(), false, Optional.of(OID), false);
        assertThat(politique.decider(autre, ecart(0))).isEqualTo(new Decision.Refuser(MotifRefus.POLITIQUE_NON_ACCEPTEE));
        assertThat(politique.decider(notre, ecart(0))).isEqualTo(new Decision.Emettre(T));
    }

    @Test
    void une_demande_portant_des_extensions_est_refusee() {
        var avecExtensions = new DemandeHorodatage(SHA256, new byte[32], Optional.empty(), false, Optional.empty(), true);
        assertThat(politique.decider(avecExtensions, ecart(0))).isEqualTo(new Decision.Refuser(MotifRefus.EXTENSION_NON_ACCEPTEE));
    }

    @Test
    void la_politique_refuse_une_configuration_incoherente() {
        Duration s = Duration.ofSeconds(1);
        Duration ms = Duration.ofMillis(100);
        assertThatThrownBy(() -> new PolitiqueHorodatage("pas-un-oid", Set.of(SHA256), s, ms, false)).hasMessageContaining("OID");
        assertThatThrownBy(() -> new PolitiqueHorodatage("1.03.4", Set.of(SHA256), s, ms, false)).hasMessageContaining("OID");
        assertThatThrownBy(() -> new PolitiqueHorodatage("3.1", Set.of(SHA256), s, ms, false)).hasMessageContaining("OID");
        assertThatThrownBy(() -> new PolitiqueHorodatage(OID, Set.of(), s, ms, false)).hasMessageContaining("SHA-2");
        assertThatThrownBy(() -> new PolitiqueHorodatage(OID, Set.of(SHA256, SHA1), s, ms, false)).hasMessageContaining("SHA-2");
        assertThatThrownBy(() -> new PolitiqueHorodatage(OID, Set.of(SHA256), Duration.ZERO, ms, false)).hasMessageContaining("positives");
        assertThatThrownBy(() -> new PolitiqueHorodatage(OID, Set.of(SHA256), s.negated(), ms, false)).hasMessageContaining("positives");
        assertThatThrownBy(() -> new PolitiqueHorodatage(OID, Set.of(SHA256), s, Duration.ZERO, false)).hasMessageContaining("positives");
        assertThatThrownBy(() -> new PolitiqueHorodatage(OID, Set.of(SHA256), s, ms.negated(), false)).hasMessageContaining("positives");
        assertThatThrownBy(() -> new PolitiqueHorodatage(OID, Set.of(SHA256), ms, s, false)).hasMessageContaining("exactitude déclarée");
        assertThat(new PolitiqueHorodatage(OID, Set.of(SHA256), ms, ms, false).tolerance()).isEqualTo(ms);
        assertThatThrownBy(() -> new PolitiqueHorodatage(null, Set.of(SHA256), s, ms, false)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PolitiqueHorodatage(OID, Set.of(SHA256), null, ms, false)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PolitiqueHorodatage(OID, Set.of(SHA256), s, null, false)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void les_condenses_connus_sont_les_trois_sha2_avec_leur_longueur() {
        assertThat(AlgorithmeCondensat.sha2(SHA256)).contains(new AlgorithmeCondensat(SHA256, 32));
        assertThat(AlgorithmeCondensat.sha2(SHA384).orElseThrow().longueur()).isEqualTo(48);
        assertThat(AlgorithmeCondensat.sha2(SHA512).orElseThrow().longueur()).isEqualTo(64);
        assertThat(AlgorithmeCondensat.sha2(SHA1)).isEmpty();
    }

    @Test
    void une_demande_est_une_valeur_immuable_qui_ne_divulgue_pas_son_empreinte() {
        byte[] empreinte = new byte[32];
        var d = new DemandeHorodatage(SHA256, empreinte, Optional.of(BigInteger.ONE), true, Optional.of(OID), false);
        empreinte[0] = 9;
        assertThat(d.empreinte()[0]).isZero();
        d.empreinte()[1] = 9;
        assertThat(d.empreinte()[1]).isZero();
        var meme = new DemandeHorodatage(SHA256, new byte[32], Optional.of(BigInteger.ONE), true, Optional.of(OID), false);
        assertThat(d).isEqualTo(meme).hasSameHashCodeAs(meme).isNotEqualTo("autre");
        assertThat(d.hashCode()).as("l'empreinte et l'algorithme comptent dans le hachage")
                .isNotEqualTo(new DemandeHorodatage(SHA384, new byte[] {1}, Optional.empty(), false, Optional.empty(), true).hashCode());
        assertThat(d).isNotEqualTo(new DemandeHorodatage(SHA384, new byte[32], Optional.of(BigInteger.ONE), true, Optional.of(OID), false));
        assertThat(d).isNotEqualTo(new DemandeHorodatage(SHA256, new byte[31], Optional.of(BigInteger.ONE), true, Optional.of(OID), false));
        assertThat(d).isNotEqualTo(new DemandeHorodatage(SHA256, new byte[32], Optional.empty(), true, Optional.of(OID), false));
        assertThat(d).isNotEqualTo(new DemandeHorodatage(SHA256, new byte[32], Optional.of(BigInteger.ONE), false, Optional.of(OID), false));
        assertThat(d).isNotEqualTo(new DemandeHorodatage(SHA256, new byte[32], Optional.of(BigInteger.ONE), true, Optional.empty(), false));
        assertThat(d).isNotEqualTo(new DemandeHorodatage(SHA256, new byte[32], Optional.of(BigInteger.ONE), true, Optional.of(OID), true));
        assertThat(d.toString()).isEqualTo("DemandeHorodatage[" + SHA256 + ", 32 octets]");
        assertThatThrownBy(() -> new DemandeHorodatage(null, empreinte, Optional.empty(), true, Optional.empty(), false))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new DemandeHorodatage(SHA256, null, Optional.empty(), true, Optional.empty(), false))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new DemandeHorodatage(SHA256, empreinte, null, true, Optional.empty(), false))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new DemandeHorodatage(SHA256, empreinte, Optional.empty(), true, null, false))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void mesures_et_decisions_exigent_leurs_champs() {
        assertThatThrownBy(() -> new MesureHorloge(null, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new MesureHorloge(T, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Decision.Emettre(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Decision.Refuser(null)).isInstanceOf(NullPointerException.class);
    }
}
