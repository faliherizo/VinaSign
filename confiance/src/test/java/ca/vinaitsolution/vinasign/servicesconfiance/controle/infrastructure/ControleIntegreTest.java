package ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.ConsulterCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.LireCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.InscriptionRevocations.StatutModifieEntreTemps;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.MotifsRevocationJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.RegistreCertificatsJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.ControleRefuse;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.EtatOperation;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.domain.OperationSensible;
import ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure.jdbc.OperationsSensiblesJdbc;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.security.cert.CertificateFactory;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * VS-156 et VS-174 sur le service complet : une révocation n'est inscrite qu'après l'approbation d'un second officier
 * de sécurité ; la suspension d'urgence vaut dès sa proposition ; l'OCSP (registre) et une CRL d'urgence portent aussitôt
 * le changement ; chaque étape est consignée.
 */
class ControleIntegreTest extends ServiceEssai {

    private static final String OPERATIONS = "/interne/v1/controle/operations";

    @Autowired JdbcTemplate jdbc;
    @Autowired JdbcClient client;
    @Autowired EmettreCertificat emettre;
    @Autowired ConsulterCertificat consulter;
    @Autowired LireCrl crl;
    @Autowired RegistreCertificatsJdbc registre;

    private EnregistrementDEssai http;
    private final String suffixe = UUID.randomUUID().toString().substring(0, 8);
    private final String officierA = "officier-a-" + suffixe;
    private final String officierB = "officier-b-" + suffixe;
    private final String auditeur = "auditeur-" + suffixe;

    @BeforeEach
    void preparer() throws Exception {
        http = new EnregistrementDEssai(portInterne);
        jdbc.update("insert into habilitation_operateur (operateur, role) values (?, 'officier-securite'), (?, 'officier-securite'), (?, 'auditeur')",
                officierA, officierB, auditeur);
    }

    private BigInteger emis() throws Exception {
        byte[] der = emettre.emettre(new EmettreCertificat.Demande("signatures", "cachet-organisation", "CN=Révocable " + suffixe + ", O=Essai",
                EnregistrementDEssai.paire().getPublic()));
        return ((X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der))).getSerialNumber();
    }

    private Reponse proposer(String nature, BigInteger numero, String motif, String proposeur) throws Exception {
        Map<String, String> parametres = motif == null ? Map.of("autorite", "signatures", "numero", numero.toString(16))
                : Map.of("autorite", "signatures", "numero", numero.toString(16), "motif", motif);
        return http.poster(OPERATIONS, Map.of("nature", nature, "parametres", parametres, "proposeur", proposeur));
    }

    private Reponse decider(String id, String decision, String decideur) throws Exception {
        return http.poster(OPERATIONS + "/" + id + "/" + decision, Map.of("decideur", decideur));
    }

    private OptionalInt statut(BigInteger numero) {
        return consulter.etat("signatures", numero).orElseThrow().revocation().map(r -> OptionalInt.of(r.codeCrl())).orElse(OptionalInt.empty());
    }

    private boolean dansLaCrl(BigInteger numero) throws Exception {
        X509CRL courante = (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(new ByteArrayInputStream(crl.courante("signatures").orElseThrow()));
        return courante.getRevokedCertificate(numero) != null;
    }

    private List<String> journal(String objet) {
        return jdbc.queryForList("select operation || ' ' || acteur from journal_operation where objet = ? order by rang", String.class, objet);
    }

    @Test
    void une_revocation_exige_un_second_officier_puis_vaut_en_ocsp_et_en_crl() throws Exception {
        BigInteger numero = emis();
        Reponse proposee = proposer("revocation-certificat", numero, "compromission-cle", officierA);
        assertThat(proposee.statut()).isEqualTo(201);
        assertThat(proposee.texte("etat")).isEqualTo("proposee");
        assertThat(proposee.texte("objet")).isEqualTo("certificat:signatures." + numero.toString(16));
        String id = proposee.texte("id");
        assertThat(statut(numero)).as("rien n'est inscrit avant l'approbation").isEmpty();

        assertThat(decider(id, "approbation", officierA).statut()).as("une seule personne : refus").isEqualTo(403);
        assertThat(decider(id, "approbation", auditeur).statut()).as("rôle absent").isEqualTo(403);
        assertThat(decider(id, "approbation", "inconnu-" + suffixe).statut()).isEqualTo(403);
        assertThat(statut(numero)).isEmpty();

        Reponse approuvee = decider(id, "approbation", officierB);
        assertThat(approuvee.statut()).isEqualTo(200);
        assertThat(approuvee.texte("etat")).isEqualTo("approuvee");
        assertThat(approuvee.texte("decideur")).isEqualTo(officierB);
        assertThat(java.time.Instant.parse(approuvee.texte("decideeLe"))).isAfterOrEqualTo(java.time.Instant.parse(approuvee.texte("proposeeLe")));
        assertThat(statut(numero)).hasValue(1);
        assertThat(dansLaCrl(numero)).as("CRL d'urgence").isTrue();
        assertThat(decider(id, "approbation", officierB).statut()).isEqualTo(409);
        assertThat(http.lire(OPERATIONS + "/" + id).texte("etat")).isEqualTo("approuvee");

        assertThat(journal("operation:" + id)).containsExactly("operation-sensible-proposee personnel:" + officierA,
                "operation-sensible-approuvee personnel:" + officierB);
        assertThat(journal("certificat:signatures." + numero.toString(16))).contains("statut-certificat-change operation:" + id);
        assertThat(proposer("revocation-certificat", numero, "compromission-cle", officierA).statut()).as("révocation définitive").isEqualTo(422);
    }

    @Test
    void la_suspension_d_urgence_vaut_des_sa_proposition_et_sa_levee_exige_deux_officiers() throws Exception {
        BigInteger numero = emis();
        Reponse suspendue = proposer("suspension-certificat", numero, null, officierA);
        assertThat(suspendue.statut()).isEqualTo(201);
        assertThat(suspendue.texte("etat")).isEqualTo("approuvee");
        assertThat(statut(numero)).hasValue(6);
        assertThat(dansLaCrl(numero)).isTrue();

        String levee = proposer("levee-suspension", numero, null, officierA).texte("id");
        assertThat(statut(numero)).hasValue(6);
        assertThat(decider(levee, "approbation", officierB).statut()).isEqualTo(200);
        assertThat(statut(numero)).isEmpty();
        assertThat(dansLaCrl(numero)).as("removeFromCRL : le certificat quitte la CRL").isFalse();
    }

    @Test
    void un_rejet_clot_et_une_execution_impossible_laisse_l_operation_proposee() throws Exception {
        BigInteger numero = emis();
        String id = proposer("revocation-certificat", numero, "remplace", officierA).texte("id");
        Reponse rejetee = decider(id, "rejet", officierA);
        assertThat(rejetee.statut()).isEqualTo(200);
        assertThat(rejetee.texte("etat")).isEqualTo("rejetee");
        assertThat(statut(numero)).isEmpty();

        String autre = proposer("revocation-certificat", numero, "remplace", officierA).texte("id");
        registre.inscrire("signatures", numero, "cessation-activite", Instant.now(), OptionalInt.empty());
        assertThat(decider(autre, "approbation", officierB).statut()).as("révoqué entre-temps").isEqualTo(422);
        assertThat(http.lire(OPERATIONS + "/" + autre).texte("etat")).isEqualTo("proposee");
        assertThat(statut(numero)).hasValue(5);
    }

    @Test
    void les_demandes_mal_formees_ou_inconnues_sont_refusees() throws Exception {
        BigInteger numero = emis();
        assertThat(proposer("inconnue", numero, null, officierA).statut()).isEqualTo(422);
        assertThat(proposer("revocation-certificat", numero, "suspension", officierA).statut()).isEqualTo(422);
        assertThat(proposer("revocation-certificat", numero, "inexistant", officierA).statut()).isEqualTo(422);
        assertThat(proposer("suspension-certificat", BigInteger.valueOf(0x7fffffff), null, officierA).statut()).as("certificat inconnu").isEqualTo(422);
        assertThat(http.poster(OPERATIONS, Map.of("nature", "suspension-certificat", "proposeur", officierA)).statut()).as("sans paramètres").isEqualTo(400);
        assertThat(http.poster(OPERATIONS, Map.of("nature", "suspension-certificat", "parametres", Map.of("autorite", "signatures", "numero", "zz"),
                "proposeur", officierA)).statut()).isEqualTo(400);
        assertThat(proposer("suspension-certificat", numero, null, "Ana@exemple.ca").statut()).isEqualTo(400);
        assertThat(http.lire(OPERATIONS + "/" + UUID.randomUUID()).statut()).isEqualTo(404);
        assertThat(decider(UUID.randomUUID().toString(), "rejet", officierA).statut()).isEqualTo(404);
    }

    @Test
    void un_role_desactive_n_habilite_plus_personne() throws Exception {
        BigInteger numero = emis();
        jdbc.update("update role_operateur_confiance set actif = false where code = 'officier-securite'");
        try {
            assertThat(proposer("suspension-certificat", numero, null, officierA).statut()).isEqualTo(403);
        } finally {
            jdbc.update("update role_operateur_confiance set actif = true where code = 'officier-securite'");
        }
        jdbc.update("update nature_operation_sensible set actif = false where code = 'suspension-certificat'");
        try {
            assertThat(proposer("suspension-certificat", numero, null, officierA).statut()).as("nature désactivée").isEqualTo(422);
        } finally {
            jdbc.update("update nature_operation_sensible set actif = true where code = 'suspension-certificat'");
        }
    }

    @Test
    void les_ecritures_sont_conditionnees_par_l_etat_lu() throws Exception {
        BigInteger numero = emis();
        assertThatThrownBy(() -> registre.inscrire("signatures", numero, "compromission-cle", Instant.now(), OptionalInt.of(6)))
                .isInstanceOf(StatutModifieEntreTemps.class).hasMessage("Statut du certificat modifié entre-temps : relire et décider de nouveau.");
        assertThatThrownBy(() -> registre.lever("signatures", numero)).isInstanceOf(StatutModifieEntreTemps.class);
        registre.inscrire("signatures", numero, "suspension", Instant.now(), OptionalInt.empty());
        assertThatThrownBy(() -> registre.inscrire("signatures", numero, "suspension", Instant.now(), OptionalInt.empty()))
                .isInstanceOf(StatutModifieEntreTemps.class);
        registre.inscrire("signatures", numero, "compromission-cle", Instant.now(), OptionalInt.of(6));
        assertThat(statut(numero)).hasValue(1);

        OperationsSensiblesJdbc operations = new OperationsSensiblesJdbc(client);
        String id = proposer("revocation-certificat", emis(), "remplace", officierA).texte("id");
        OperationSensible proposee = operations.trouver(UUID.fromString(id)).orElseThrow();
        assertThat(proposee.parametres()).containsEntry("autorite", "signatures").containsEntry("motif", "remplace").hasSize(3);
        assertThat(proposee.nature().personnes()).isEqualTo(2);
        assertThat(decider(id, "rejet", officierB).statut()).isEqualTo(200);
        OperationSensible perimee = proposee.rejeter(new OperationSensible.Decision(proposee.proposition().par(), Instant.now()),
                java.util.Set.of("officier-securite"));
        assertThatThrownBy(() -> operations.decider(perimee)).as("décidée entre-temps").isInstanceOf(ControleRefuse.DejaDecidee.class);
        assertThat(operations.trouver(UUID.randomUUID())).isEmpty();
        assertThat(operations.trouver(UUID.fromString(id)).orElseThrow().etat()).isEqualTo(EtatOperation.REJETEE);

        MotifsRevocationJdbc motifs = new MotifsRevocationJdbc(client);
        assertThat(motifs.suspension().code()).isEqualTo("suspension");
        assertThat(motifs.actif("compromission-cle").orElseThrow().codeCrl()).isEqualTo(1);
        jdbc.update("update motif_revocation_certificat set actif = false where code = 'privilege-retire'");
        try {
            assertThat(motifs.actif("privilege-retire")).isEqualTo(Optional.empty());
        } finally {
            jdbc.update("update motif_revocation_certificat set actif = true where code = 'privilege-retire'");
        }
    }
}
