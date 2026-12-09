package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage.JetonImpossible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.DemandeHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MesureHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MotifRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HorodaterTest {

    private static final String SHA256 = "2.16.840.1.101.3.4.2.1";
    private static final Instant T = Instant.parse("2026-12-05T12:00:00Z");

    /** Protocole factice : la réponse décrit ce qui a été décidé, pour que l'essai lise l'issue. */
    private static final class ProtocoleTemoin implements ProtocoleHorodatage {
        boolean enPanne;

        @Override
        public DemandeHorodatage lire(byte[] corps) {
            String texte = new String(corps, StandardCharsets.US_ASCII);
            if (texte.equals("illisible")) {
                throw new DemandeIllisible(new IllegalArgumentException());
            }
            return new DemandeHorodatage(texte, new byte[32], Optional.empty(), false, Optional.empty(), false);
        }

        @Override
        public byte[] emettre(DemandeHorodatage demande, BigInteger numeroSerie, Instant instant) {
            if (enPanne) {
                throw new JetonImpossible(new IllegalStateException("module"));
            }
            return ("jeton " + numeroSerie + " " + instant).getBytes(StandardCharsets.US_ASCII);
        }

        @Override
        public byte[] refuser(MotifRefus motif) {
            return ("refus " + motif).getBytes(StandardCharsets.US_ASCII);
        }
    }

    private final ProtocoleTemoin protocole = new ProtocoleTemoin();
    private final Horodater horodater = new Horodater(
            new PolitiqueHorodatage("1.3.6.1.4.1.32473.1.2", Set.of(SHA256), Duration.ofSeconds(1), Duration.ofMillis(100), false),
            () -> new MesureHorloge(T, Optional.of(Duration.ZERO)), protocole, () -> BigInteger.valueOf(42));

    private String repondre(String corps) {
        return new String(horodater.repondre(corps.getBytes(StandardCharsets.US_ASCII)), StandardCharsets.US_ASCII);
    }

    @Test
    void une_demande_acceptee_recoit_un_jeton_numerote_a_l_instant_mesure() {
        assertThat(repondre(SHA256)).isEqualTo("jeton 42 " + T);
    }

    @Test
    void une_demande_refusee_recoit_le_refus_du_protocole() {
        assertThat(repondre("1.3.14.3.2.26")).isEqualTo("refus ALGORITHME_REFUSE");
    }

    @Test
    void une_demande_illisible_recoit_badDataFormat_et_non_une_erreur() {
        assertThat(repondre("illisible")).isEqualTo("refus DEMANDE_MALFORMEE");
    }

    @Test
    void un_module_en_panne_rend_systemFailure_du_protocole_et_non_une_erreur_http() {
        protocole.enPanne = true;
        assertThat(repondre(SHA256)).isEqualTo("refus ECHEC_SYSTEME");
    }
}
