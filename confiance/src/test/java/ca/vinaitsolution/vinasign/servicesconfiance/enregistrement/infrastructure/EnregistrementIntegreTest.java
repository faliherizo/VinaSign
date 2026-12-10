package ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.infrastructure;

import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.demande;
import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.depot;
import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.paire;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.application.port.DemandesCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.DemandeDejaDecidee;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.MotifRefus;
import ca.vinaitsolution.vinasign.servicesconfiance.enregistrement.domain.Operateur;
import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.security.KeyPair;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

class EnregistrementIntegreTest extends ServiceEssai {

    private static final String SUJET = "CN=Cachet Clinique Essai, O=Clinique Essai, C=CA";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DemandesCertificat demandes;

    private EnregistrementDEssai ra;
    private KeyPair cle;

    @BeforeEach
    void preparer() throws Exception {
        ra = new EnregistrementDEssai(portInterne);
        cle = paire();
    }

    private String deposer(String demandeur) throws Exception {
        Reponse r = ra.deposer(depot("cachet-organisation", SUJET, demande(cle, cle), demandeur));
        assertThat(r.statut()).isEqualTo(201);
        return r.texte("id");
    }

    private List<String> operations(String id) {
        return jdbc.queryForList("select operation || ' ' || acteur from journal_operation where objet = ? order by rang",
                String.class, "demande:" + id);
    }

    @Test
    void une_demande_approuvee_par_un_second_operateur_recoit_un_cachet_de_l_ac_signatures() throws Exception {
        String id = deposer("op-demandeur");
        assertThat(ra.lire(EnregistrementDEssai.RACINE + "/demandes/" + id).corps().path("etat").asString()).isEqualTo("en-attente");

        Reponse approbation = ra.approuver(id, "op-approbateur");
        assertThat(approbation.statut()).isEqualTo(200);
        X509Certificate cachet = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(
                new ByteArrayInputStream(Base64.getDecoder().decode(approbation.texte("certificat"))));
        X509Certificate ac = ChainePem.lire(CERTIFICATS.fichier("ac-signatures.pem")).get(0);
        cachet.verify(ac.getPublicKey());
        assertThat(cachet.getPublicKey()).isEqualTo(cle.getPublic());
        assertThat(cachet.getSubjectX500Principal().getName()).contains("CN=Cachet Clinique Essai", "O=Clinique Essai")
                .doesNotContain("Rédigé par le porteur");
        assertThat(cachet.getKeyUsage()).startsWith(true, true, false, false, false, false, false);
        assertThat(cachet.getBasicConstraints()).isEqualTo(-1);
        assertThat(cachet.getSerialNumber().toString(16)).isEqualTo(approbation.texte("numero"));

        var vue = ra.lire(EnregistrementDEssai.RACINE + "/demandes/" + id).corps();
        assertThat(vue.path("etat").asString()).isEqualTo("approuvee");
        assertThat(vue.path("approbateur").asString()).isEqualTo("op-approbateur");
        assertThat(java.time.Instant.parse(vue.path("decideeLe").asString())).isAfterOrEqualTo(java.time.Instant.parse(vue.path("deposeeLe").asString()));
        assertThat(vue.path("demandeur").asString()).isEqualTo("op-demandeur");
        assertThat(vue.path("certificat").path("numero").asString()).isEqualTo(approbation.texte("numero"));
        assertThat(jdbc.queryForObject("select count(*) from certificat_emis where autorite = 'signatures' and numero = ?",
                Integer.class, approbation.texte("numero"))).as("inscrit au registre : statut OCSP").isEqualTo(1);
        assertThat(operations(id)).containsExactly("demande-certificat-deposee personnel:op-demandeur",
                "demande-certificat-approuvee personnel:op-approbateur");
        assertThat(jdbc.queryForList("select details from journal_operation where objet = ?", String.class, "demande:" + id))
                .allSatisfy(details -> assertThat(details).doesNotContain("Clinique"))
                .last().asString().contains("certificat=" + approbation.texte("numero"));
    }

    @Test
    void le_demandeur_ne_decide_pas_sa_demande_et_une_demande_ne_se_decide_qu_une_fois() throws Exception {
        String id = deposer("op-a");
        assertThat(ra.approuver(id, "op-a").statut()).isEqualTo(403);
        assertThat(ra.refuser(id, "op-a", "pieces-insuffisantes").statut()).isEqualTo(403);
        Reponse inconnu = ra.refuser(id, "op-b", "motif-invente");
        assertThat(inconnu.statut()).isEqualTo(422);
        assertThat(inconnu.texte("erreur")).isEqualTo("Motif de refus absent du référentiel ou inactif.");

        Reponse refus = ra.refuser(id, "op-b", "pieces-insuffisantes");
        assertThat(refus.statut()).isEqualTo(200);
        assertThat(refus.texte("etat")).isEqualTo("refusee");
        assertThat(refus.texte("motif")).isEqualTo("pieces-insuffisantes");
        Reponse seconde = ra.approuver(id, "op-c");
        assertThat(seconde.statut()).isEqualTo(409);
        assertThat(seconde.texte("erreur")).isEqualTo("Demande déjà décidée.");
        assertThat(operations(id)).containsExactly("demande-certificat-deposee personnel:op-a",
                "demande-certificat-refusee personnel:op-b");
        assertThat(jdbc.queryForObject("select details from journal_operation where objet = ? and operation = 'demande-certificat-refusee'",
                String.class, "demande:" + id)).isEqualTo("autorite=signatures;motif=pieces-insuffisantes;profil=cachet-organisation");
    }

    @Test
    void de_deux_approbations_simultanees_une_seule_emet() throws Exception {
        String id = deposer("op-a");
        CyclicBarrier depart = new CyclicBarrier(2);
        List<CompletableFuture<Integer>> approbations = List.of("op-b", "op-c").stream().map(op -> CompletableFuture.supplyAsync(() -> {
            try {
                depart.await();
                return ra.approuver(id, op).statut();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).toList();
        assertThat(approbations.stream().map(CompletableFuture::join).toList()).containsExactlyInAnyOrder(200, 409);
        assertThat(operations(id)).hasSize(2);
    }

    /** Course perdue entre la lecture et l'écriture : la mise à jour conditionnelle refuse la seconde décision. */
    @Test
    void une_decision_ecrite_sur_une_demande_decidee_entre_temps_est_refusee() throws Exception {
        UUID id = UUID.fromString(deposer("op-a"));
        DemandeCertificat lue = demandes.trouver(id).orElseThrow().demande();
        demandes.decider(lue.approuver(new Operateur("op-b"), Instant.parse("2026-12-06T10:00:00Z")));
        DemandeCertificat perdante = lue.refuser(new Operateur("op-c"), new MotifRefus("demande-en-double"), Instant.parse("2026-12-06T10:00:01Z"));
        assertThatThrownBy(() -> demandes.decider(perdante)).isInstanceOf(DemandeDejaDecidee.class);
        assertThat(jdbc.queryForObject("select approbateur from demande_certificat where id = ?", String.class, id)).isEqualTo("op-b");
    }

    @Test
    void une_emission_refusee_par_l_ac_remet_la_demande_en_attente() throws Exception {
        Reponse depot = ra.deposer(depot("cachet-organisation", "O=Sans nom commun", demande(cle, cle), "op-a"));
        String id = depot.texte("id");
        Reponse approbation = ra.approuver(id, "op-b");
        assertThat(approbation.statut()).isEqualTo(400);
        assertThat(approbation.texte("erreur")).contains("nom commun");
        assertThat(ra.lire(EnregistrementDEssai.RACINE + "/demandes/" + id).corps().path("etat").asString()).isEqualTo("en-attente");
        assertThat(operations(id)).containsExactly("demande-certificat-deposee personnel:op-a");
    }

    @Test
    void les_depots_invalides_sont_refuses_aux_frontieres() throws Exception {
        assertThat(ra.deposer(depot("ac-emettrice", SUJET, demande(cle, cle), "op-a")).statut()).isEqualTo(422);
        assertThat(ra.deposer(depot("tsa", SUJET, demande(cle, cle), "op-a")).statut()).isEqualTo(422);
        Reponse sansPreuve = ra.deposer(depot("cachet-organisation", SUJET, demande(cle, paire()), "op-a"));
        assertThat(sansPreuve.statut()).isEqualTo(400);
        assertThat(sansPreuve.texte("erreur")).contains("non signée par sa clé");
        assertThat(ra.deposer(depot("cachet-organisation", SUJET, "%%%", "op-a")).statut()).isEqualTo(400);
        assertThat(ra.deposer(depot("cachet-organisation", SUJET, "AQID", "op-a")).texte("erreur")).as("DER illisible")
                .contains("Demande PKCS#10 illisible");
        assertThat(ra.deposer(depot("cachet-organisation", SUJET, null, "op-a")).statut()).isEqualTo(400);
        Reponse courriel = ra.deposer(depot("cachet-organisation", SUJET, demande(cle, cle), "jean.dupont@clinique.ca"));
        assertThat(courriel.statut()).isEqualTo(400);
        assertThat(courriel.texte("erreur")).doesNotContain("dupont");
        assertThat(ra.lire(EnregistrementDEssai.RACINE + "/demandes/" + UUID.randomUUID()).statut()).isEqualTo(404);
        assertThat(ra.approuver(UUID.randomUUID().toString(), "op-b").statut()).isEqualTo(404);
    }

    @Test
    void les_motifs_viennent_du_referentiel_en_base() throws Exception {
        List<String> codes = jdbc.queryForList("select code from motif_refus_enregistrement where actif order by ordre, code", String.class);
        assertThat(codes).contains("identite-non-verifiee", "pieces-insuffisantes", "sujet-incorrect", "organisation-inadmissible",
                "demande-en-double");
        var motifs = ra.lire(EnregistrementDEssai.RACINE + "/motifs-refus").corps();
        assertThat(motifs.findValuesAsString("code")).isEqualTo(codes);
        assertThat(motifs.get(0).path("libelles").path("en").asString()).isNotBlank();

        String code = "motif-essai-" + UUID.randomUUID().toString().substring(0, 8);
        jdbc.update("insert into motif_refus_enregistrement (code, libelle_fr, libelle_en, ordre) values (?, 'Essai', 'Test', 999)", code);
        assertThat(ra.lire(EnregistrementDEssai.RACINE + "/motifs-refus").corps().findValuesAsString("code")).contains(code);
        String id = deposer("op-a");
        assertThat(ra.refuser(id, "op-b", code).statut()).as("motif ajouté en base : sans redéploiement").isEqualTo(200);

        jdbc.update("update motif_refus_enregistrement set actif = false where code = ?", code);
        assertThat(ra.refuser(deposer("op-a"), "op-b", code).statut()).as("motif désactivé").isEqualTo(422);
    }

    @Test
    void la_base_refuse_un_approbateur_qui_est_le_demandeur() throws Exception {
        String id = deposer("op-a");
        assertThatThrownBy(() -> jdbc.update("update demande_certificat set etat = 'approuvee', approbateur = demandeur, "
                + "decidee_le = now() where id = ?::uuid", id)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update demande_certificat set etat = 'refusee', approbateur = 'op-b', "
                + "decidee_le = now() where id = ?::uuid", id)).as("refus sans motif").isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void les_adaptateurs_refusent_franchement_une_cle_ou_un_certificat_illisible() {
        assertThatThrownBy(() -> EmissionParAutorite.cle(new byte[] {1})).isInstanceOf(IllegalStateException.class)
                .hasMessage("Clé publique de la demande inutilisable.");
        assertThatThrownBy(() -> EmissionParAutorite.x509(new byte[] {1})).isInstanceOf(IllegalStateException.class)
                .hasMessage("Certificat émis illisible.");
        assertThat(new EnregistrementProprietes(null).admissibles()).isEmpty();
        assertThat(new EnregistrementProprietes(Map.of("a", java.util.Set.of("p"))).admissibles()).containsKey("a");
    }
}
