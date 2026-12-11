package ca.vinaitsolution.vinasign.servicesconfiance.controle.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.ConsulterCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.LireCrl;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ChangementStatut;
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

    /** Révocation pour compromission : la date présumée est exigée par le référentiel (attribut du motif). */
    private Reponse proposerCompromission(BigInteger numero, String motif, String date, String proposeur) throws Exception {
        Map<String, String> parametres = new java.util.HashMap<>(Map.of("autorite", "signatures", "numero", numero.toString(16), "motif", motif));
        if (date != null) {
            parametres.put("dateCompromission", date);
        }
        return http.poster(OPERATIONS, Map.of("nature", "revocation-certificat", "parametres", parametres, "proposeur", proposeur));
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
        String compromise = Instant.now().minusSeconds(3600).truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString();
        Reponse proposee = proposerCompromission(numero, "compromission-cle", compromise, officierA);
        assertThat(proposee.statut()).isEqualTo(201);
        assertThat(proposee.texte("etat")).isEqualTo("proposee");
        assertThat(proposee.texte("objet")).isEqualTo("certificat:signatures." + numero.toString(16));
        String id = proposee.texte("id");
        assertThat(statut(numero)).as("rien n'est inscrit avant l'approbation").isEmpty();

        Reponse memePersonne = decider(id, "approbation", officierA);
        assertThat(memePersonne.statut()).as("une seule personne : refus").isEqualTo(403);
        assertThat(memePersonne.texte("code")).isEqualTo("meme-personne");
        Reponse auditeurRefuse = decider(id, "approbation", auditeur);
        assertThat(auditeurRefuse.statut()).as("rôle absent").isEqualTo(403);
        assertThat(auditeurRefuse.texte("code")).isEqualTo("habilitation-insuffisante");
        assertThat(decider(id, "approbation", "inconnu-" + suffixe).statut()).isEqualTo(403);
        assertThat(statut(numero)).isEmpty();

        Reponse approuvee = decider(id, "approbation", officierB);
        assertThat(approuvee.statut()).isEqualTo(200);
        assertThat(approuvee.texte("etat")).isEqualTo("approuvee");
        assertThat(approuvee.texte("decideur")).isEqualTo(officierB);
        assertThat(java.time.Instant.parse(approuvee.texte("decideeLe"))).isAfterOrEqualTo(java.time.Instant.parse(approuvee.texte("proposeeLe")));
        assertThat(statut(numero)).hasValue(1);
        assertThat(dansLaCrl(numero)).as("CRL d'urgence").isTrue();
        Reponse deuxieme = decider(id, "approbation", officierB);
        assertThat(deuxieme.statut()).isEqualTo(409);
        assertThat(deuxieme.texte("code")).isEqualTo("deja-decidee");
        assertThat(http.lire(OPERATIONS + "/" + id).texte("etat")).isEqualTo("approuvee");

        assertThat(journal("operation:" + id)).containsExactly("operation-sensible-proposee personnel:" + officierA,
                "operation-sensible-approuvee personnel:" + officierB);
        assertThat(journal("certificat:signatures." + numero.toString(16))).contains("statut-certificat-change operation:" + id);
        assertThat(jdbc.queryForObject("select details from journal_operation where operation = 'statut-certificat-change' and acteur = ?",
                String.class, "operation:" + id)).contains("dateCompromission=" + compromise);
        X509CRL courante = (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(new ByteArrayInputStream(crl.courante("signatures").orElseThrow()));
        byte[] invalidite = courante.getRevokedCertificate(numero).getExtensionValue(org.bouncycastle.asn1.x509.Extension.invalidityDate.getId());
        assertThat(org.bouncycastle.asn1.ASN1GeneralizedTime.getInstance(org.bouncycastle.asn1.ASN1OctetString.getInstance(invalidite).getOctets())
                .getDate().toInstant()).as("invalidityDate, RFC 5280 § 5.3.2").isEqualTo(Instant.parse(compromise));
        Reponse definitive = proposerCompromission(numero, "compromission-cle", compromise, officierA);
        assertThat(definitive.statut()).as("révocation définitive").isEqualTo(422);
        assertThat(definitive.texte("code")).isEqualTo("revocation-refusee");
    }

    @Test
    void la_date_de_compromission_est_exigee_par_le_motif_qui_l_exige_seulement_et_jamais_future() throws Exception {
        BigInteger numero = emis();
        String passee = Instant.now().minusSeconds(60).toString();
        Reponse manquante = proposerCompromission(numero, "compromission-ac", null, officierA);
        assertThat(manquante.statut()).isEqualTo(422);
        assertThat(manquante.texte("code")).isEqualTo("revocation-refusee");
        assertThat(proposerCompromission(numero, "remplace", passee, officierA).texte("code")).as("superflue").isEqualTo("revocation-refusee");
        assertThat(proposerCompromission(numero, "compromission-cle", Instant.now().plusSeconds(3600).toString(), officierA).texte("code"))
                .as("future").isEqualTo("revocation-refusee");
        Reponse illisible = proposerCompromission(numero, "compromission-cle", "hier", officierA);
        assertThat(illisible.statut()).isEqualTo(400);
        assertThat(illisible.texte("code")).isEqualTo("parametres-invalides");
        Reponse acceptee = proposerCompromission(numero, "compromission-ac", passee, officierA);
        assertThat(acceptee.statut()).isEqualTo(201);
        assertThat(acceptee.corps().path("parametres").path("dateCompromission").asString()).isEqualTo(passee);
    }

    @Test
    void la_liste_des_revocations_a_confirmer_donne_les_plus_recentes_d_abord_sans_les_expirees() throws Exception {
        BigInteger numeroPremiere = emis();
        String premiere = proposer("revocation-certificat", numeroPremiere, "remplace", officierA).texte("id");
        String seconde = proposer("revocation-certificat", emis(), "remplace", officierA).texte("id");
        String expiree = proposer("revocation-certificat", emis(), "remplace", officierA).texte("id");
        jdbc.update("update operation_sensible set proposee_le = proposee_le - interval '2 days' where id = ?::uuid", expiree);
        String rejetee = proposer("revocation-certificat", emis(), "remplace", officierA).texte("id");
        decider(rejetee, "rejet", officierA);

        Reponse liste = http.lire(OPERATIONS + "?etat=proposee&nature=revocation-certificat");
        assertThat(liste.statut()).isEqualTo(200);
        List<String> ids = new java.util.ArrayList<>();
        liste.corps().forEach(o -> ids.add(o.path("id").asString()));
        assertThat(ids).contains(seconde, premiere).doesNotContain(expiree, rejetee);
        assertThat(ids.indexOf(seconde)).as("plus récentes d'abord").isLessThan(ids.indexOf(premiere));
        liste.corps().forEach(o -> assertThat(o.path("etat").asString()).isEqualTo("proposee"));
        Map<String, String> parametresPremiere = new java.util.HashMap<>();
        liste.corps().forEach(o -> {
            if (o.path("id").asString().equals(premiere)) {
                o.path("parametres").properties().forEach(p -> parametresPremiere.put(p.getKey(), p.getValue().asString()));
            }
        });
        assertThat(parametresPremiere).as("paramètres relus avec la liste, chaque valeur sous sa clé")
                .containsExactlyInAnyOrderEntriesOf(Map.of("autorite", "signatures", "numero", numeroPremiere.toString(16), "motif", "remplace"));

        List<String> toutes = new java.util.ArrayList<>();
        http.lire(OPERATIONS + "?nature=revocation-certificat").corps().forEach(o -> toutes.add(o.path("id").asString()));
        assertThat(toutes).contains(expiree, rejetee);
        Reponse inconnu = http.lire(OPERATIONS + "?etat=perdue");
        assertThat(inconnu.statut()).isEqualTo(400);
        assertThat(inconnu.texte("code")).isEqualTo("parametres-invalides");
        assertThat(http.lire(OPERATIONS + "?nature=inexistante").corps()).isEmpty();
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
        registre.inscrire("signatures", numero, new ChangementStatut("cessation-activite", Instant.now(), Optional.empty()), OptionalInt.empty());
        assertThat(decider(autre, "approbation", officierB).statut()).as("révoqué entre-temps").isEqualTo(422);
        assertThat(http.lire(OPERATIONS + "/" + autre).texte("etat")).isEqualTo("proposee");
        assertThat(statut(numero)).hasValue(5);
    }

    @Test
    void les_demandes_mal_formees_ou_inconnues_sont_refusees() throws Exception {
        BigInteger numero = emis();
        Reponse natureInconnue = proposer("inconnue", numero, null, officierA);
        assertThat(natureInconnue.statut()).isEqualTo(422);
        assertThat(natureInconnue.texte("code")).isEqualTo("controle-refuse");
        assertThat(proposer("revocation-certificat", numero, "suspension", officierA).statut()).isEqualTo(422);
        assertThat(proposer("revocation-certificat", numero, "inexistant", officierA).statut()).isEqualTo(422);
        assertThat(proposer("suspension-certificat", BigInteger.valueOf(0x7fffffff), null, officierA).statut()).as("certificat inconnu").isEqualTo(422);
        assertThat(http.poster(OPERATIONS, Map.of("nature", "suspension-certificat", "proposeur", officierA)).statut()).as("sans paramètres").isEqualTo(400);
        assertThat(http.poster(OPERATIONS, Map.of("nature", "suspension-certificat", "parametres", Map.of("autorite", "signatures", "numero", "zz"),
                "proposeur", officierA)).statut()).isEqualTo(400);
        Reponse courriel = proposer("suspension-certificat", numero, null, "Ana@exemple.ca");
        assertThat(courriel.statut()).isEqualTo(400);
        assertThat(courriel.texte("code")).isEqualTo("parametres-invalides");
        assertThat(courriel.texte("erreur")).doesNotContain("Ana@exemple.ca");
        Reponse introuvable = http.lire(OPERATIONS + "/" + UUID.randomUUID());
        assertThat(introuvable.statut()).isEqualTo(404);
        assertThat(introuvable.texte("code")).isEqualTo("introuvable");
        Reponse malForme = http.lire(OPERATIONS + "/pas-un-uuid");
        assertThat(malForme.statut()).isEqualTo(400);
        assertThat(malForme.texte("code")).isEqualTo("parametres-invalides");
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
        assertThatThrownBy(() -> registre.inscrire("signatures", numero, new ChangementStatut("compromission-cle", Instant.now(), Optional.empty()), OptionalInt.of(6)))
                .isInstanceOf(StatutModifieEntreTemps.class).hasMessage("Statut du certificat modifié entre-temps : relire et décider de nouveau.");
        assertThatThrownBy(() -> registre.lever("signatures", numero)).isInstanceOf(StatutModifieEntreTemps.class);
        registre.inscrire("signatures", numero, new ChangementStatut("suspension", Instant.now(), Optional.empty()), OptionalInt.empty());
        assertThatThrownBy(() -> registre.inscrire("signatures", numero, new ChangementStatut("suspension", Instant.now(), Optional.empty()), OptionalInt.empty()))
                .isInstanceOf(StatutModifieEntreTemps.class);
        registre.inscrire("signatures", numero, new ChangementStatut("compromission-cle", Instant.now(), Optional.empty()), OptionalInt.of(6));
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
