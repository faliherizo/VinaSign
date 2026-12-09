package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.demande;
import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.paire;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.ProfilConfigure;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import java.io.ByteArrayInputStream;
import java.security.KeyPair;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * VS-173 — certificat individuel éphémère émis sans opérateur sur attestation d'identité fraîche (VS-ADR-012), par la
 * vraie AC « Signatures » d'essai (SoftHSM2), sur le connecteur interne en mTLS.
 */
class CertificatIndividuelIntegreTest extends ServiceEssai {

    private static final String CHEMIN = EnregistrementDEssai.RACINE + "/certificats-individuels";
    private static final String SUJET = "CN=Personne Essai, GIVENNAME=Personne, SURNAME=Essai, C=CA";

    @Autowired
    JdbcTemplate jdbc;

    private EnregistrementDEssai ra;
    private KeyPair cle;

    @BeforeEach
    void preparer() throws Exception {
        ra = new EnregistrementDEssai(portInterne);
        cle = paire();
    }

    private Map<String, Object> corps(String profil, String demande, String assurance, Instant verifieeLe) {
        Map<String, Object> attestation = new LinkedHashMap<>();
        attestation.put("fournisseur", "fournisseur-essai");
        attestation.put("methode", "document-et-selfie");
        attestation.put("assurance", assurance);
        attestation.put("reference", "verif-" + System.nanoTime());
        attestation.put("verifieeLe", verifieeLe.toString());
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("autorite", "signatures");
        corps.put("profil", profil);
        corps.put("sujet", SUJET);
        corps.put("demandePkcs10", demande);
        corps.put("attestation", attestation);
        corps.put("demandeur", "plateforme");
        return corps;
    }

    private Reponse emettre(Map<String, Object> corps) throws Exception {
        return ra.poster(CHEMIN, corps);
    }

    @Test
    void une_identite_verifiee_a_l_instant_obtient_un_certificat_d_une_heure_au_plus_sans_operateur() throws Exception {
        Map<String, Object> demande = corps("certificat-individuel", demande(cle, cle), "substantiel", Instant.now().minusSeconds(30));
        Reponse r = emettre(demande);
        assertThat(r.statut()).as(r.corps().toString()).isEqualTo(201);

        X509Certificate certificat = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(
                new ByteArrayInputStream(Base64.getDecoder().decode(r.texte("certificat"))));
        certificat.verify(ChainePem.lire(CERTIFICATS.fichier("ac-signatures.pem")).get(0).getPublicKey());
        assertThat(certificat.getPublicKey()).isEqualTo(cle.getPublic());
        assertThat(certificat.getSubjectX500Principal().getName()).contains("CN=Personne Essai").doesNotContain("Rédigé par le porteur");
        assertThat(certificat.getKeyUsage()).startsWith(true, true, false, false, false, false, false);
        assertThat(certificat.getBasicConstraints()).isEqualTo(-1);
        assertThat(Duration.between(certificat.getNotBefore().toInstant(), certificat.getNotAfter().toInstant()))
                .isLessThanOrEqualTo(Duration.ofHours(1));
        assertThat(certificat.getSerialNumber().toString(16)).isEqualTo(r.texte("numero"));

        assertThat(jdbc.queryForObject("select count(*) from certificat_emis where autorite = 'signatures' and numero = ?",
                Integer.class, r.texte("numero"))).as("inscrit au registre : statut OCSP et CRL").isEqualTo(1);
        List<Map<String, Object>> traces = jdbc.queryForList("select acteur, details from journal_operation where operation = 'certificat-individuel-emis' and objet = ?",
                "certificat:" + r.texte("numero"));
        assertThat(traces).singleElement().satisfies(t -> {
            assertThat(t.get("acteur")).isEqualTo("personnel:plateforme");
            String details = (String) t.get("details");
            assertThat(details).contains("fournisseur-essai", "substantiel", (String) ((Map<?, ?>) demande.get("attestation")).get("reference"))
                    .doesNotContain("Personne", "Essai,");
        });
    }

    @Test
    void une_attestation_perimee_ou_d_un_niveau_non_accepte_est_refusee_sans_emission() throws Exception {
        long avant = jdbc.queryForObject("select count(*) from certificat_emis", Long.class);
        Reponse perimee = emettre(corps("certificat-individuel", demande(cle, cle), "eleve", Instant.now().minus(Duration.ofMinutes(16))));
        assertThat(perimee.statut()).isEqualTo(422);
        assertThat(perimee.texte("erreur")).contains("trop ancienne");
        assertThat(emettre(corps("certificat-individuel", demande(cle, cle), "faible", Instant.now())).statut()).isEqualTo(422);
        assertThat(emettre(corps("certificat-individuel", demande(cle, cle), "eleve", Instant.now().plusSeconds(120))).statut()).isEqualTo(422);
        assertThat(jdbc.queryForObject("select count(*) from certificat_emis", Long.class)).isEqualTo(avant);
    }

    @Test
    void un_profil_hors_emission_individuelle_ou_une_cle_non_prouvee_est_refuse() throws Exception {
        assertThat(emettre(corps("cachet-organisation", demande(cle, cle), "eleve", Instant.now())).statut())
                .as("le cachet ne s'obtient qu'à deux personnes").isEqualTo(422);
        assertThat(emettre(corps("certificat-individuel", demande(cle, paire()), "eleve", Instant.now())).statut()).isEqualTo(400);
        Map<String, Object> sansAttestation = corps("certificat-individuel", demande(cle, cle), "eleve", Instant.now());
        sansAttestation.remove("attestation");
        assertThat(emettre(sansAttestation).statut()).isEqualTo(400);
        Map<String, Object> sansDemandeur = corps("certificat-individuel", demande(cle, cle), "eleve", Instant.now());
        sansDemandeur.put("demandeur", "Nom Personnel");
        assertThat(emettre(sansDemandeur).statut()).isEqualTo(400);
    }

    @Test
    void seul_un_profil_d_entite_finale_ephemere_peut_etre_ouvert_a_l_emission_individuelle() {
        ProfilConfigure court = new ProfilConfigure(false, null, Set.of(UsageCle.SIGNATURE_NUMERIQUE), List.of(), false, null, Duration.ofHours(1), false);
        ProfilConfigure long_ = new ProfilConfigure(false, null, Set.of(UsageCle.SIGNATURE_NUMERIQUE), List.of(), false, null,
                Duration.ofHours(1).plusNanos(1), false);
        ProfilConfigure ac = new ProfilConfigure(true, 0, Set.of(UsageCle.SIGNATURE_NUMERIQUE), List.of(), false, null, Duration.ofMinutes(1), false);
        Map<String, ProfilConfigure> profils = Map.of("court", court, "long", long_, "ac", ac);
        Duration maximale = Duration.ofHours(1);

        EmissionIndividuelleConfiguration.exigerEphemeres(Map.of("signatures", Set.of("court"), "infrastructure", Set.of("court")), profils, maximale);
        EmissionIndividuelleConfiguration.exigerEphemeres(Map.of(), profils, maximale);
        assertThatThrownBy(() -> EmissionIndividuelleConfiguration.exigerEphemeres(Map.of("signatures", Set.of("long")), profils, maximale))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("« long »");
        assertThatThrownBy(() -> EmissionIndividuelleConfiguration.exigerEphemeres(Map.of("signatures", Set.of("ac")), profils, maximale))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("« ac »");
        assertThatThrownBy(() -> EmissionIndividuelleConfiguration.exigerEphemeres(Map.of("signatures", Set.of("absent")), profils, maximale))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("inconnu");
    }

    @Test
    void sans_declaration_aucun_profil_ni_niveau_n_est_ouvert() {
        EmissionIndividuelleProprietes vide = new EmissionIndividuelleProprietes(null, null, Duration.ofMinutes(15), Duration.ofHours(1));
        assertThat(vide.admissibles()).isEmpty();
        assertThat(vide.assurances()).isEmpty();
        EmissionIndividuelleProprietes p = new EmissionIndividuelleProprietes(Map.of("a", Set.of("p")), Set.of("eleve"), Duration.ofMinutes(5), Duration.ofMinutes(30));
        assertThat(p.admissibles()).containsKey("a");
        assertThat(p.assurances()).containsExactly("eleve");
        assertThat(p.fraicheur()).isEqualTo(Duration.ofMinutes(5));
        assertThat(p.validiteMaximale()).isEqualTo(Duration.ofMinutes(30));
    }
}
