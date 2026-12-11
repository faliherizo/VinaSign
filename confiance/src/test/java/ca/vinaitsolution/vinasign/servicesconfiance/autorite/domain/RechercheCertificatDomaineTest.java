package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * VS-174, console : numéro de série saisi tel qu'au certificat, statut déduit du registre, date de compromission exigée
 * par le motif qui l'exige seulement.
 */
class RechercheCertificatDomaineTest {

    private static final Instant T = Instant.parse("2027-03-10T14:00:00Z");
    private static final MotifRevocation COMPROMISSION = new MotifRevocation("compromission-cle", 1, true);
    private static final MotifRevocation REMPLACE = new MotifRevocation("remplace", 4);

    private static FicheCertificat fiche(Optional<FicheCertificat.Revocation> revocation) {
        return new FicheCertificat("signatures", BigInteger.valueOf(0x4f2a), "cachet-organisation", T.minusSeconds(3600), T.plusSeconds(3600),
                revocation);
    }

    @Test
    void le_numero_s_accepte_en_majuscules_avec_ou_sans_separateurs() {
        BigInteger attendu = new BigInteger("4f2a910c7d13e855", 16);
        assertThat(NumeroSerie.lire("4F:2A:91:0C:7D:13:E8:55")).isEqualTo(attendu);
        assertThat(NumeroSerie.lire("4f2a910c7d13e855")).isEqualTo(attendu);
        assertThat(NumeroSerie.lire("00:4F:2A:91:0C:7D:13:E8:55")).as("zéro de tête du DER").isEqualTo(attendu);
        assertThat(NumeroSerie.lire("1")).isEqualTo(BigInteger.ONE);
        assertThat(NumeroSerie.lire("ff".repeat(20))).isEqualTo(new BigInteger("ff".repeat(20), 16));
    }

    @Test
    void un_numero_mal_forme_nul_ou_trop_long_est_refuse_sans_etre_recopie() {
        for (String invalide : new String[] {"", ":4f", "4f:", "4f::2a", "zz", "4f 2a", "0", "00:00", "01" + "ff".repeat(20),
                "1".repeat(63)}) {
            assertThatThrownBy(() -> NumeroSerie.lire(invalide)).as(invalide).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageStartingWith("Numéro de série");
        }
        assertThatThrownBy(() -> NumeroSerie.lire(null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(NumeroSerie.lire("0".repeat(60) + "1")).as("longueur admise avec zéros de tête").isEqualTo(BigInteger.ONE);
        String vingtOctetsAvecZeroDer = "00:" + String.join(":", java.util.Collections.nCopies(20, "ff"));
        assertThat(vingtOctetsAvecZeroDer).hasSize(62);
        assertThat(NumeroSerie.lire(vingtOctetsAvecZeroDer)).as("20 octets séparés, précédés du zéro du DER : longueur maximale admise")
                .isEqualTo(new BigInteger("ff".repeat(20), 16));
    }

    @Test
    void le_statut_se_deduit_de_la_revocation_et_de_l_echeance() {
        var revocation = Optional.of(new FicheCertificat.Revocation(T.minusSeconds(60), "compromission-cle", 1));
        var suspension = Optional.of(new FicheCertificat.Revocation(T.minusSeconds(60), "suspension", PolitiqueRevocation.SUSPENSION));
        Instant echeance = T.plusSeconds(3600);
        assertThat(fiche(Optional.empty()).statut(T)).isEqualTo(StatutRegistre.VALIDE);
        assertThat(fiche(Optional.empty()).statut(echeance)).isEqualTo(StatutRegistre.EXPIRE);
        assertThat(fiche(Optional.empty()).statut(echeance.minusNanos(1))).isEqualTo(StatutRegistre.VALIDE);
        assertThat(fiche(revocation).statut(T)).isEqualTo(StatutRegistre.REVOQUE);
        assertThat(fiche(revocation).statut(echeance)).as("la révocation prime sur l'expiration").isEqualTo(StatutRegistre.REVOQUE);
        assertThat(fiche(suspension).statut(T)).isEqualTo(StatutRegistre.SUSPENDU);
        assertThat(fiche(suspension).statut(echeance)).isEqualTo(StatutRegistre.EXPIRE);
        assertThat(StatutRegistre.VALIDE.code()).isEqualTo("valide");
        assertThat(StatutRegistre.REVOQUE.code()).isEqualTo("revoque");
        assertThat(StatutRegistre.SUSPENDU.code()).isEqualTo("suspendu");
        assertThat(StatutRegistre.EXPIRE.code()).isEqualTo("expire");
    }

    @Test
    void une_fiche_est_complete() {
        Instant d = T;
        BigInteger n = BigInteger.ONE;
        Optional<FicheCertificat.Revocation> aucune = Optional.empty();
        assertThatThrownBy(() -> new FicheCertificat(null, n, "p", d, d, aucune)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new FicheCertificat("a", null, "p", d, d, aucune)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new FicheCertificat("a", n, null, d, d, aucune)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new FicheCertificat("a", n, "p", null, d, aucune)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new FicheCertificat("a", n, "p", d, null, aucune)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new FicheCertificat("a", n, "p", d, d, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new FicheCertificat.Revocation(null, "m", 1)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new FicheCertificat.Revocation(d, null, 1)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void la_date_de_compromission_accompagne_le_motif_qui_l_exige_et_lui_seulement_jamais_future() {
        assertThat(new MotifRevocation("x", 1).exigeDateCompromission()).isFalse();
        assertThatThrownBy(() -> PolitiqueRevocation.exigerDateCompromission(COMPROMISSION, Optional.empty(), T))
                .isInstanceOf(RevocationRefusee.class).hasMessage("Ce motif exige la date de compromission présumée.");
        assertThatThrownBy(() -> PolitiqueRevocation.exigerDateCompromission(REMPLACE, Optional.of(T.minusSeconds(1)), T))
                .isInstanceOf(RevocationRefusee.class).hasMessage("Une date de compromission n'est admise que pour un motif qui l'exige.");
        assertThatThrownBy(() -> PolitiqueRevocation.exigerDateCompromission(COMPROMISSION, Optional.of(T.plusNanos(1)), T))
                .isInstanceOf(RevocationRefusee.class).hasMessage("La date de compromission présumée ne peut pas être dans le futur.");
        assertThatCode(() -> PolitiqueRevocation.exigerDateCompromission(COMPROMISSION, Optional.of(T), T)).doesNotThrowAnyException();
        assertThatCode(() -> PolitiqueRevocation.exigerDateCompromission(REMPLACE, Optional.empty(), T)).doesNotThrowAnyException();
    }

    @Test
    void un_changement_de_statut_et_une_entree_de_crl_portent_la_date_de_compromission() {
        var changement = new ChangementStatut("compromission-cle", T, Optional.of(T.minusSeconds(60)));
        assertThat(changement.compromission()).contains(T.minusSeconds(60));
        assertThatThrownBy(() -> new ChangementStatut(null, T, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ChangementStatut("m", null, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new ChangementStatut("m", T, null)).isInstanceOf(NullPointerException.class);
        assertThat(new CertificatRevoque(BigInteger.TEN, T, 1).compromission()).isEmpty();
        assertThat(new CertificatRevoque(BigInteger.TEN, T, 1, Optional.of(T)).compromission()).contains(T);
        assertThatThrownBy(() -> new CertificatRevoque(BigInteger.TEN, T, 1, null)).isInstanceOf(NullPointerException.class);
    }
}
