package ca.vinaitsolution.vinasign.servicesconfiance.autorite.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.ArchiveCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.InventaireAutorites;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.FicheCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.StatutRegistre;
import java.math.BigInteger;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Console d'exploitation : recherche d'un certificat par numéro de série, état des AC et de leurs CRL. */
class ConsoleAutoriteApplicationTest {

    private static final Instant T = Instant.parse("2027-03-10T14:00:00Z");
    private static final BigInteger NUMERO = new BigInteger("4f2a91", 16);
    private final List<BigInteger> recherches = new ArrayList<>();

    private RechercherCertificat recherche(List<FicheCertificat> fiches) {
        return new RechercherCertificat(n -> {
            recherches.add(n);
            return fiches;
        }, (a, n) -> "signatures".equals(a) ? Optional.of("CN=Clinique Rivière-Claire") : Optional.empty(), Clock.fixed(T, ZoneOffset.UTC));
    }

    private static FicheCertificat fiche(String autorite, Optional<FicheCertificat.Revocation> revocation) {
        return new FicheCertificat(autorite, NUMERO, "cachet-organisation", T.minusSeconds(60), T.plusSeconds(60), revocation);
    }

    @Test
    void chaque_ac_qui_a_emis_ce_numero_est_rendue_avec_son_statut_et_son_titulaire() {
        var revoque = Optional.of(new FicheCertificat.Revocation(T.minusSeconds(1), "remplace", 4));
        List<RechercherCertificat.Trouve> trouves = recherche(List.of(fiche("signatures", Optional.empty()), fiche("infrastructure", revoque)))
                .rechercher("4F:2A:91");
        assertThat(recherches).containsExactly(NUMERO);
        assertThat(trouves).extracting(RechercherCertificat.Trouve::statut).containsExactly(StatutRegistre.VALIDE, StatutRegistre.REVOQUE);
        assertThat(trouves.get(0).titulaire()).contains("CN=Clinique Rivière-Claire");
        assertThat(trouves.get(1).titulaire()).isEmpty();
    }

    @Test
    void un_numero_absent_est_introuvable_et_un_numero_mal_forme_n_est_pas_cherche() {
        assertThatThrownBy(() -> recherche(List.of()).rechercher("01")).isInstanceOf(CertificatIntrouvable.class)
                .hasMessage("Aucun certificat de ce numéro de série au registre.");
        recherches.clear();
        assertThatThrownBy(() -> recherche(List.of()).rechercher("xyz")).isInstanceOf(IllegalArgumentException.class);
        assertThat(recherches).isEmpty();
        FicheCertificat f = fiche("signatures", Optional.empty());
        assertThatThrownBy(() -> new RechercherCertificat.Trouve(null, StatutRegistre.VALIDE, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RechercherCertificat.Trouve(f, null, Optional.empty())).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new RechercherCertificat.Trouve(f, StatutRegistre.VALIDE, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void la_supervision_donne_chaque_ac_et_la_derniere_crl_des_seules_ac_en_ligne() {
        var racine = new InventaireAutorites.Autorite("racine", "CN=Racine", "Hors ligne (coffre)", T.plusSeconds(9999), false);
        var signatures = new InventaireAutorites.Autorite("signatures", "CN=AC Signatures", "HSM site A, partition 2", T.plusSeconds(999), true);
        var muette = new InventaireAutorites.Autorite("infrastructure", "CN=AC Infra", "HSM site A, partition 3", T.plusSeconds(999), true);
        CrlPubliee crl = new CrlPubliee(1280, T.minusSeconds(60), T.plusSeconds(3600));
        Map<String, CrlPubliee> archivees = Map.of("signatures", crl, "racine", new CrlPubliee(3, T, T.plusSeconds(1)));
        ArchiveCrl archive = new ArchiveCrl() {
            @Override
            public Optional<CrlPubliee> derniere(String autorite) {
                return Optional.ofNullable(archivees.get(autorite));
            }

            @Override
            public void enregistrer(String autorite, CrlPubliee c, byte[] der) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Optional<byte[]> courante(String autorite) {
                throw new UnsupportedOperationException();
            }
        };
        SuperviserAutorites.Etat etat = new SuperviserAutorites(() -> List.of(racine, signatures, muette), archive).etat();
        assertThat(etat.autorites()).containsExactly(racine, signatures, muette);
        assertThat(etat.crl()).containsExactly(new SuperviserAutorites.CrlCourante("signatures", crl));
    }

    @Test
    void une_ac_inventoriee_est_complete() {
        assertThatThrownBy(() -> new InventaireAutorites.Autorite(null, "s", "e", T, true)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new InventaireAutorites.Autorite("c", null, "e", T, true)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new InventaireAutorites.Autorite("c", "s", null, T, true)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new InventaireAutorites.Autorite("c", "s", "e", null, true)).isInstanceOf(NullPointerException.class);
    }
}
