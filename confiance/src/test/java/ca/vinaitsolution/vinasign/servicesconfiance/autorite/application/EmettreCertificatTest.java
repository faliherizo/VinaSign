package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat.Collaborateurs;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat.Demande;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat.Inconnu;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.FabriqueCertificats;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AutoriteEmettrice;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AutoriteEmettrice.EmissionRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;

class EmettreCertificatTest {

    private static final Instant T0 = Instant.parse("2027-01-01T00:00:00Z");
    private static final Duration AN = Duration.ofDays(365);

    private final ProfilCertificat tsa = new ProfilCertificat("tsa", false, OptionalInt.empty(),
            Set.of(UsageCle.SIGNATURE_NUMERIQUE), List.of(ProfilCertificat.HORODATAGE), true, Optional.empty(), AN, false);
    private final ProfilCertificat racine = new ProfilCertificat("racine", true, OptionalInt.of(1),
            Set.of(UsageCle.SIGNATURE_CERTIFICAT, UsageCle.SIGNATURE_CRL), List.of(), false, Optional.empty(), AN.multipliedBy(20), false);
    private final AutoriteEmettrice signatures = new AutoriteEmettrice("CN=AC Signatures", T0, T0.plus(AN.multipliedBy(5)),
            true, OptionalInt.of(0));

    private final List<String> evenements = new ArrayList<>();
    private boolean fabriqueEnPanne;

    private final FabriqueCertificats fabrique = new FabriqueCertificats() {
        @Override
        public byte[] emettre(String autorite, Emission emission, PublicKey cleSujet) {
            if (fabriqueEnPanne) {
                throw new IllegalStateException("module hors service");
            }
            evenements.add("signé par " + autorite + " " + emission.numero());
            return new byte[] { 1 };
        }

        @Override
        public byte[] autoSigner(String autorite, Emission emission, PublicKey cle) {
            evenements.add("auto-signé " + autorite + " " + emission.fin());
            return new byte[] { 2 };
        }
    };

    private final EmettreCertificat emettre = new EmettreCertificat(Map.of("tsa", tsa, "racine", racine),
            code -> "signatures".equals(code) ? Optional.of(signatures) : Optional.empty(), fabrique,
            new Collaborateurs((autorite, e) -> evenements.add("inscrit " + autorite + " " + e.numero()),
                    (autorite, e) -> evenements.add("consigné " + autorite + " " + e.reference()),
                    () -> BigInteger.valueOf(255), Clock.fixed(T0.plusSeconds(60), ZoneOffset.UTC)));

    private static PublicKey cle() throws Exception {
        return KeyPairGenerator.getInstance("EC").generateKeyPair().getPublic();
    }

    @Test
    void le_certificat_est_signe_puis_consigne_avant_d_etre_rendu() throws Exception {
        byte[] certificat = emettre.emettre(new Demande("signatures", "tsa", "CN=VinaSign Time", cle()));
        assertThat(certificat).containsExactly(1);
        assertThat(evenements).containsExactly("signé par signatures 255", "inscrit signatures 255",
                "consigné signatures certificat:ff");
    }

    @Test
    void un_echec_du_module_ne_laisse_aucune_trace_d_emission() {
        fabriqueEnPanne = true;
        assertThatThrownBy(() -> emettre.emettre(new Demande("signatures", "tsa", "CN=x", cle())))
                .isInstanceOf(IllegalStateException.class);
        assertThat(evenements).isEmpty();
    }

    @Test
    void un_profil_ou_une_ac_inconnus_sont_refuses() {
        assertThatThrownBy(() -> emettre.emettre(new Demande("signatures", "inconnu", "CN=x", cle())))
                .isInstanceOf(Inconnu.class).hasMessageContaining("profil").hasMessageContaining("inconnu");
        assertThatThrownBy(() -> emettre.emettre(new Demande("racine-hors-ligne", "tsa", "CN=x", cle())))
                .isInstanceOf(Inconnu.class).hasMessageContaining("AC");
        assertThat(evenements).isEmpty();
    }

    @Test
    void les_regles_du_domaine_s_appliquent_avant_toute_signature() {
        assertThatThrownBy(() -> emettre.emettre(new Demande("signatures", "racine", "CN=x", cle())))
                .isInstanceOf(EmissionRefusee.class);
        assertThat(evenements).isEmpty();
    }

    @Test
    void la_racine_est_auto_signee_et_consignee() throws Exception {
        assertThat(emettre.autoSigner("racine", "racine", "CN=Racine", cle())).containsExactly(2);
        assertThat(evenements).as("la racine n'est pas inscrite : aucune AC en ligne ne répond de son statut")
                .containsExactly("auto-signé racine " + T0.plusSeconds(60).plus(AN.multipliedBy(20)), "consigné racine certificat:ff");
    }

    @Test
    void les_dependances_et_la_cle_sont_obligatoires() {
        assertThatThrownBy(() -> new Demande("a", "b", "CN=x", null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Collaborateurs(null, (a, e) -> {}, () -> BigInteger.ONE, Clock.systemUTC()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Collaborateurs((a, e) -> {}, null, () -> BigInteger.ONE, Clock.systemUTC()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Collaborateurs((a, e) -> {}, (a, e) -> {}, null, Clock.systemUTC()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Collaborateurs((a, e) -> {}, (a, e) -> {}, () -> BigInteger.ONE, null))
                .isInstanceOf(NullPointerException.class);
    }
}
