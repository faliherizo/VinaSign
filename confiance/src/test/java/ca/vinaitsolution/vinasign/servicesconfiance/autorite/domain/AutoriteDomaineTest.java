package ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.AutoriteEmettrice.EmissionRefusee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat.ProfilIncoherent;

class AutoriteDomaineTest {

    private static final Instant T0 = Instant.parse("2027-01-01T00:00:00Z");
    private static final Duration AN = Duration.ofDays(365);
    private static final Set<UsageCle> AC = Set.of(UsageCle.SIGNATURE_CERTIFICAT, UsageCle.SIGNATURE_CRL);
    private static final Set<UsageCle> SIGNATURE = Set.of(UsageCle.SIGNATURE_NUMERIQUE);
    private static final String POLITIQUE = "1.3.6.1.4.1.32473.1.1";

    static ProfilCertificat ac(OptionalInt chemin, Duration validite) {
        return new ProfilCertificat("ac", true, chemin, AC, List.of(), false, Optional.of(POLITIQUE), validite, false);
    }

    static ProfilCertificat tsa(Duration validite) {
        return new ProfilCertificat("tsa", false, OptionalInt.empty(), SIGNATURE, List.of(ProfilCertificat.HORODATAGE), true,
                Optional.of(POLITIQUE), validite, false);
    }

    @Nested
    class Profil {

        @Test
        void une_ac_et_une_tsa_coherentes_sont_acceptees() {
            assertThat(ac(OptionalInt.of(0), AN).usages()).containsExactlyInAnyOrderElementsOf(AC);
            assertThat(tsa(AN).usagesEtendus()).containsExactly(ProfilCertificat.HORODATAGE);
            assertThat(new ProfilCertificat("ocsp", false, OptionalInt.empty(), SIGNATURE,
                    List.of(ProfilCertificat.SIGNATURE_OCSP), false, Optional.empty(), AN, true).ocspSansVerification()).isTrue();
        }

        @Test
        void les_collections_sont_copiees() {
            var usages = new java.util.HashSet<>(AC);
            var profil = new ProfilCertificat("ac", true, OptionalInt.empty(), usages, new java.util.ArrayList<>(), false,
                    Optional.empty(), AN, false);
            usages.clear();
            assertThat(profil.usages()).hasSize(2);
            assertThatThrownBy(() -> profil.usagesEtendus().add("1.2")).isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        void un_profil_sans_usage_ou_sans_duree_est_refuse() {
            assertThatThrownBy(() -> new ProfilCertificat("x", false, OptionalInt.empty(), Set.of(), List.of(), false,
                    Optional.empty(), AN, false)).isInstanceOf(ProfilIncoherent.class).hasMessageContaining("« x »");
            assertThatThrownBy(() -> ac(OptionalInt.empty(), Duration.ZERO)).isInstanceOf(ProfilIncoherent.class);
            assertThatThrownBy(() -> ac(OptionalInt.empty(), Duration.ofDays(-1))).isInstanceOf(ProfilIncoherent.class);
        }

        @Test
        void un_oid_mal_forme_est_refuse() {
            assertThatThrownBy(() -> new ProfilCertificat("x", false, OptionalInt.empty(), SIGNATURE, List.of("1.02"), false,
                    Optional.empty(), AN, false)).isInstanceOf(ProfilIncoherent.class);
            assertThatThrownBy(() -> new ProfilCertificat("x", false, OptionalInt.empty(), SIGNATURE, List.of(), false,
                    Optional.of("politique"), AN, false)).isInstanceOf(ProfilIncoherent.class);
        }

        @Test
        void une_ac_signe_certificats_et_crl_sans_usage_etendu() {
            assertThatThrownBy(() -> new ProfilCertificat("x", true, OptionalInt.empty(), Set.of(UsageCle.SIGNATURE_CERTIFICAT),
                    List.of(), false, Optional.empty(), AN, false)).isInstanceOf(ProfilIncoherent.class);
            assertThatThrownBy(() -> new ProfilCertificat("x", true, OptionalInt.empty(), AC, List.of("1.2.3"), false,
                    Optional.empty(), AN, false)).isInstanceOf(ProfilIncoherent.class);
        }

        @Test
        void une_entite_finale_ne_signe_ni_certificat_ni_crl_et_n_a_pas_de_chemin() {
            assertThatThrownBy(() -> new ProfilCertificat("x", false, OptionalInt.empty(), Set.of(UsageCle.SIGNATURE_CRL),
                    List.of(), false, Optional.empty(), AN, false)).isInstanceOf(ProfilIncoherent.class);
            assertThatThrownBy(() -> new ProfilCertificat("x", false, OptionalInt.of(0), SIGNATURE, List.of(), false,
                    Optional.empty(), AN, false)).isInstanceOf(ProfilIncoherent.class);
        }

        @Test
        void une_longueur_de_chemin_negative_est_refusee() {
            assertThatThrownBy(() -> ac(OptionalInt.of(-1), AN)).isInstanceOf(ProfilIncoherent.class);
        }

        @Test
        void une_tsa_porte_le_seul_usage_horodatage_critique_et_la_seule_signature() {
            String h = ProfilCertificat.HORODATAGE;
            assertThatThrownBy(() -> new ProfilCertificat("x", false, OptionalInt.empty(), SIGNATURE, List.of(h), false,
                    Optional.empty(), AN, false)).isInstanceOf(ProfilIncoherent.class);
            assertThatThrownBy(() -> new ProfilCertificat("x", false, OptionalInt.empty(), SIGNATURE, List.of(h, "1.2.3"), true,
                    Optional.empty(), AN, false)).isInstanceOf(ProfilIncoherent.class);
            assertThatThrownBy(() -> new ProfilCertificat("x", false, OptionalInt.empty(),
                    Set.of(UsageCle.SIGNATURE_NUMERIQUE, UsageCle.NON_REPUDIATION), List.of(h), true, Optional.empty(), AN, false))
                    .isInstanceOf(ProfilIncoherent.class);
        }

        @Test
        void ocsp_nocheck_est_reserve_au_delegue_ocsp() {
            assertThatThrownBy(() -> new ProfilCertificat("x", false, OptionalInt.empty(), SIGNATURE, List.of(), false,
                    Optional.empty(), AN, true)).isInstanceOf(ProfilIncoherent.class);
        }
    }

    @Nested
    class Emettrice {

        private final AutoriteEmettrice signatures = new AutoriteEmettrice("CN=AC Signatures", T0, T0.plus(AN.multipliedBy(5)),
                true, OptionalInt.of(0));

        @Test
        void la_validite_commence_maintenant_et_suit_le_profil() {
            Emission e = signatures.planifier(tsa(AN), "CN=VinaSign Time,O=Vina", BigInteger.TEN, T0.plusSeconds(5));
            assertThat(e.debut()).isEqualTo(T0.plusSeconds(5));
            assertThat(e.fin()).isEqualTo(T0.plusSeconds(5).plus(AN));
            assertThat(e.reference()).isEqualTo("certificat:a");
        }

        @Test
        void la_validite_peut_finir_exactement_avec_l_emettrice() {
            Emission e = signatures.planifier(tsa(AN.multipliedBy(5)), "CN=TSA", BigInteger.ONE, T0);
            assertThat(e.fin()).isEqualTo(signatures.fin());
        }

        @Test
        void une_validite_qui_survit_a_l_emettrice_est_refusee_plutot_que_tronquee() {
            assertThatThrownBy(() -> signatures.planifier(tsa(AN), "CN=TSA", BigInteger.ONE, signatures.fin().minusSeconds(1)))
                    .isInstanceOf(EmissionRefusee.class).hasMessageContaining("dépasse");
        }

        @Test
        void un_emetteur_qui_n_est_pas_une_ac_ne_peut_rien_emettre() {
            var feuille = new AutoriteEmettrice("CN=TSA", T0, T0.plus(AN), false, OptionalInt.empty());
            assertThatThrownBy(() -> feuille.planifier(tsa(AN), "CN=x", BigInteger.ONE, T0))
                    .isInstanceOf(EmissionRefusee.class).hasMessageContaining("n'est pas une AC");
        }

        @Test
        void une_emettrice_hors_validite_refuse() {
            assertThatThrownBy(() -> signatures.planifier(tsa(AN), "CN=x", BigInteger.ONE, T0.minusMillis(1)))
                    .isInstanceOf(EmissionRefusee.class).hasMessageContaining("en cours de validité");
            assertThatThrownBy(() -> signatures.planifier(tsa(Duration.ofSeconds(1)), "CN=x", BigInteger.ONE,
                    signatures.fin().plusMillis(1))).isInstanceOf(EmissionRefusee.class).hasMessageContaining("en cours de validité");
            assertThat(signatures.planifier(tsa(Duration.ofMillis(1)), "CN=x", BigInteger.ONE, signatures.fin().minusMillis(1)))
                    .isNotNull();
        }

        @Test
        void la_longueur_de_chemin_borne_les_ac_subordonnees() {
            var racine = new AutoriteEmettrice("CN=Racine", T0, T0.plus(AN.multipliedBy(20)), true, OptionalInt.of(1));
            assertThat(racine.planifier(ac(OptionalInt.of(0), AN), "CN=AC", BigInteger.TWO, T0).profil().autorite()).isTrue();
            assertThatThrownBy(() -> racine.planifier(ac(OptionalInt.of(1), AN), "CN=AC", BigInteger.TWO, T0))
                    .isInstanceOf(EmissionRefusee.class).hasMessageContaining("longueur de chemin");
            assertThatThrownBy(() -> racine.planifier(ac(OptionalInt.empty(), AN), "CN=AC", BigInteger.TWO, T0))
                    .isInstanceOf(EmissionRefusee.class);
            assertThatThrownBy(() -> signatures.planifier(ac(OptionalInt.of(0), AN), "CN=AC", BigInteger.TWO, T0))
                    .isInstanceOf(EmissionRefusee.class);
        }

        @Test
        void une_emettrice_sans_contrainte_de_chemin_emet_toute_ac() {
            var libre = new AutoriteEmettrice("CN=Libre", T0, T0.plus(AN.multipliedBy(20)), true, OptionalInt.empty());
            assertThat(libre.planifier(ac(OptionalInt.empty(), AN), "CN=AC", BigInteger.TWO, T0)).isNotNull();
        }

        @Test
        void une_racine_est_auto_signee_et_seule_une_ac_peut_l_etre() {
            Emission racine = AutoriteEmettrice.racine(ac(OptionalInt.of(1), AN.multipliedBy(20)), "CN=Racine", BigInteger.ONE, T0);
            assertThat(racine.fin()).isEqualTo(T0.plus(AN.multipliedBy(20)));
            assertThatThrownBy(() -> AutoriteEmettrice.racine(tsa(AN), "CN=x", BigInteger.ONE, T0))
                    .isInstanceOf(EmissionRefusee.class);
        }
    }

    @Nested
    class Certificat {

        @ParameterizedTest
        @ValueSource(strings = { "O=Vina", "Vina", "CN=", "CN=a,,O=b", "" })
        void un_sujet_sans_nom_commun_est_refuse(String sujet) {
            assertThatThrownBy(() -> new Emission(tsa(AN), sujet, BigInteger.ONE, T0, T0.plus(AN)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        void un_sujet_complet_est_accepte() {
            assertThat(new Emission(tsa(AN), "CN=VinaSign Time, O=Vina IT Solution, 2.5.4.97=NTRCA-1", BigInteger.ONE, T0,
                    T0.plusSeconds(1)).sujet()).startsWith("CN=");
        }

        @Test
        void le_numero_de_serie_est_positif_et_tient_en_vingt_octets() {
            BigInteger max = BigInteger.ONE.shiftLeft(159).subtract(BigInteger.ONE);
            assertThat(new Emission(tsa(AN), "CN=x", max, T0, T0.plusSeconds(1)).numero()).isEqualTo(max);
            for (BigInteger refuse : List.of(BigInteger.ZERO, BigInteger.ONE.negate(), max.add(BigInteger.ONE))) {
                assertThatThrownBy(() -> new Emission(tsa(AN), "CN=x", refuse, T0, T0.plusSeconds(1)))
                        .isInstanceOf(IllegalArgumentException.class);
            }
        }

        @Test
        void la_fin_suit_le_debut() {
            assertThatThrownBy(() -> new Emission(tsa(AN), "CN=x", BigInteger.ONE, T0, T0))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    class Publication {

        @Test
        void une_adresse_http_sur_un_domaine_qualifie_est_acceptee() {
            assertThat(AdressePublication.de("http://pki.vina-it.ca/crl/signatures.crl")).hasToString(
                    "http://pki.vina-it.ca/crl/signatures.crl");
        }

        @ParameterizedTest
        @ValueSource(strings = { "https://pki.vina-it.ca/a.crl", "http://localhost/a.crl", "http://pki.localhost/a.crl",
                "http://127.0.0.1/a.crl", "http://pki/a.crl", "http://pki.vina-it.ca/a.crl?x=1", "http://pki.vina-it.ca/a#b",
                "http://u@pki.vina-it.ca/a.crl", "ldap://pki.vina-it.ca/cn=a", "urn:x:y" })
        void les_adresses_injoignables_ou_non_conformes_sont_refusees(String adresse) {
            assertThatThrownBy(() -> AdressePublication.de(adresse)).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
