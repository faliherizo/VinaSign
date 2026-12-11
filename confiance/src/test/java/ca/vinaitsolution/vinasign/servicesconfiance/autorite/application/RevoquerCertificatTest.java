package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.RevoquerCertificat.Cible;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.ArchiveCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.InscriptionRevocations;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.JournalDesRevocations;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.MotifsRevocation;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ChangementStatut;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.MotifRevocation;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.PolitiqueCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.RevocationRefusee;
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
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** VS-174 — statut inscrit, consigné avec l'opération qui l'a décidé, puis porté par une CRL d'urgence. */
class RevoquerCertificatTest {

    private static final Instant T = Instant.parse("2027-01-01T00:00:00Z");
    private static final Cible CIBLE = new Cible("signatures", BigInteger.valueOf(0x1f));
    private static final Map<String, MotifRevocation> MOTIFS = Map.of("compromission-cle", new MotifRevocation("compromission-cle", 1),
            "suspension", new MotifRevocation("suspension", 6), "compromission-ac", new MotifRevocation("compromission-ac", 2, true));

    private final Map<BigInteger, Optional<EtatCertificat.Revocation>> registre = new HashMap<>(Map.of(BigInteger.valueOf(0x1f), Optional.empty()));
    private final List<String> evenements = new ArrayList<>();
    private RuntimeException panneCrl;

    private final InscriptionRevocations inscription = new InscriptionRevocations() {
        @Override
        public void inscrire(String autorite, BigInteger numero, ChangementStatut c, OptionalInt attendu) {
            evenements.add("inscrit " + autorite + " " + numero.toString(16) + " " + c.motif() + " " + c.le() + " " + attendu
                    + c.compromission().map(d -> " compromise " + d).orElse(""));
            registre.put(numero, Optional.of(new EtatCertificat.Revocation(c.le(), MOTIFS.get(c.motif()).codeCrl())));
        }

        @Override
        public void lever(String autorite, BigInteger numero) {
            evenements.add("levé " + autorite + " " + numero.toString(16));
            registre.put(numero, Optional.empty());
        }
    };

    private final JournalDesRevocations journal = new JournalDesRevocations() {
        @Override
        public void statutChange(String autorite, BigInteger numero, ChangementStatut c, String operation) {
            evenements.add("journal " + autorite + " " + numero.toString(16) + " " + c.motif() + " " + operation
                    + c.compromission().map(d -> " compromise " + d).orElse(""));
        }

        @Override
        public void crlUrgenteDifferee(String autorite, String cause) {
            evenements.add("crl différée " + autorite + " " + cause);
        }
    };

    private final ArchiveCrl archive = new ArchiveCrl() {
        @Override
        public Optional<CrlPubliee> derniere(String autorite) {
            return Optional.empty();
        }

        @Override
        public void enregistrer(String autorite, CrlPubliee crl, byte[] der) {
            if (panneCrl != null) {
                throw panneCrl;
            }
            evenements.add("crl " + autorite + " " + crl.numero());
        }

        @Override
        public Optional<byte[]> courante(String autorite) {
            return Optional.empty();
        }
    };

    private RevoquerCertificat statut() {
        Clock horloge = Clock.fixed(T, ZoneOffset.UTC);
        PublierCrl crl = new PublierCrl(Map.of("signatures", new PolitiqueCrl(Duration.ofHours(12), Duration.ofDays(7))), archive,
                (a, c, r) -> new byte[1], new PublierCrl.Sources((a, i) -> List.of(), (a, c) -> { }, horloge));
        MotifsRevocation motifs = new MotifsRevocation() {
            @Override
            public Optional<MotifRevocation> actif(String code) {
                return Optional.ofNullable(MOTIFS.get(code));
            }

            @Override
            public MotifRevocation suspension() {
                return MOTIFS.get("suspension");
            }
        };
        ConsulterCertificat consulter = new ConsulterCertificat((a, n) -> registre.containsKey(n)
                ? Optional.of(new EtatCertificat(T.minusSeconds(3600), T.plusSeconds(3600), registre.get(n))) : Optional.empty());
        return new RevoquerCertificat(consulter, inscription, motifs, new RevoquerCertificat.Suites(crl, journal, horloge));
    }

    @Test
    void la_revocation_est_inscrite_consignee_puis_publiee_par_une_crl_d_urgence() {
        statut().revoquer(CIBLE, "compromission-cle", Optional.empty(), "operation:o1");
        assertThat(evenements).containsExactly("inscrit signatures 1f compromission-cle " + T + " OptionalInt.empty",
                "journal signatures 1f compromission-cle operation:o1", "crl signatures 1");
        evenements.clear();
        assertThatThrownBy(() -> statut().revoquer(CIBLE, "compromission-cle", Optional.empty(), "operation:o2")).isInstanceOf(RevocationRefusee.class);
        assertThatThrownBy(() -> statut().verifierRevocation(CIBLE, "compromission-cle", Optional.empty())).isInstanceOf(RevocationRefusee.class);
        assertThat(evenements).isEmpty();
    }

    @Test
    void la_suspension_se_leve_ou_devient_une_revocation() {
        RevoquerCertificat s = statut();
        s.verifierSuspension(CIBLE);
        s.suspendre(CIBLE, "operation:o1");
        assertThat(evenements).containsExactly("inscrit signatures 1f suspension " + T + " OptionalInt.empty",
                "journal signatures 1f suspension operation:o1", "crl signatures 1");
        assertThatThrownBy(() -> s.verifierSuspension(CIBLE)).isInstanceOf(RevocationRefusee.class);
        s.verifierLevee(CIBLE);
        evenements.clear();
        s.lever(CIBLE, "operation:o2");
        assertThat(evenements).containsExactly("levé signatures 1f", "journal signatures 1f levee-suspension operation:o2", "crl signatures 1");
        assertThatThrownBy(() -> s.lever(CIBLE, "operation:o3")).isInstanceOf(RevocationRefusee.class);
        s.suspendre(CIBLE, "operation:o4");
        evenements.clear();
        s.verifierRevocation(CIBLE, "compromission-cle", Optional.empty());
        s.revoquer(CIBLE, "compromission-cle", Optional.empty(), "operation:o5");
        assertThat(evenements.getFirst()).isEqualTo("inscrit signatures 1f compromission-cle " + T + " OptionalInt[6]");
    }

    @Test
    void un_certificat_revoque_ou_deja_suspendu_ne_se_suspend_pas_meme_sans_verification_prealable() {
        RevoquerCertificat s = statut();
        s.suspendre(CIBLE, "operation:o1");
        evenements.clear();
        assertThatThrownBy(() -> s.suspendre(CIBLE, "operation:o2")).isInstanceOf(RevocationRefusee.class)
                .hasMessage("Seul un certificat en vigueur peut être suspendu.");
        s.revoquer(CIBLE, "compromission-cle", Optional.empty(), "operation:o3");
        evenements.clear();
        assertThatThrownBy(() -> s.suspendre(CIBLE, "operation:o4")).isInstanceOf(RevocationRefusee.class);
        assertThat(evenements).isEmpty();
    }

    @Test
    void une_crl_d_urgence_en_echec_ne_defait_pas_le_changement_et_est_consignee() {
        panneCrl = new IllegalStateException("module");
        statut().revoquer(CIBLE, "compromission-cle", Optional.empty(), "operation:o1");
        assertThat(evenements).containsExactly("inscrit signatures 1f compromission-cle " + T + " OptionalInt.empty",
                "journal signatures 1f compromission-cle operation:o1", "crl différée signatures IllegalStateException");
        assertThat(registre.get(CIBLE.numero())).isPresent();
    }

    @Test
    void certificat_inconnu_ou_motif_inactif_sont_refuses() {
        Cible inconnue = new Cible("signatures", BigInteger.TEN);
        assertThatThrownBy(() -> statut().verifierSuspension(inconnue)).isInstanceOf(RevocationRefusee.class)
                .hasMessage("Certificat inconnu du registre de l'AC « signatures ».");
        assertThatThrownBy(() -> statut().verifierRevocation(CIBLE, "retire", Optional.empty())).isInstanceOf(RevocationRefusee.class)
                .hasMessage("Motif de révocation inconnu ou inactif : « retire ».");
        assertThatThrownBy(() -> statut().verifierLevee(CIBLE)).isInstanceOf(RevocationRefusee.class);
        assertThat(evenements).isEmpty();
    }

    @Test
    void une_compromission_exige_sa_date_passee_qui_est_inscrite_et_consignee() {
        RevoquerCertificat s = statut();
        Instant compromise = T.minusSeconds(900);
        assertThatThrownBy(() -> s.verifierRevocation(CIBLE, "compromission-ac", Optional.empty())).isInstanceOf(RevocationRefusee.class)
                .hasMessage("Ce motif exige la date de compromission présumée.");
        assertThatThrownBy(() -> s.verifierRevocation(CIBLE, "compromission-cle", Optional.of(compromise)))
                .isInstanceOf(RevocationRefusee.class);
        assertThatThrownBy(() -> s.revoquer(CIBLE, "compromission-ac", Optional.of(T.plusSeconds(1)), "operation:o1"))
                .isInstanceOf(RevocationRefusee.class).hasMessage("La date de compromission présumée ne peut pas être dans le futur.");
        assertThat(evenements).isEmpty();
        s.verifierRevocation(CIBLE, "compromission-ac", Optional.of(compromise));
        s.revoquer(CIBLE, "compromission-ac", Optional.of(compromise), "operation:o2");
        assertThat(evenements).containsExactly("inscrit signatures 1f compromission-ac " + T + " OptionalInt.empty compromise " + compromise,
                "journal signatures 1f compromission-ac operation:o2 compromise " + compromise, "crl signatures 1");
    }
}
