package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.demande;
import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.depot;
import static ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.paire;
import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.EnregistrementDEssai.Reponse;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.EmettreCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ChangementStatut;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.RegistreCertificatsJdbc;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * VS-174, console : un certificat se retrouve par le numéro de série tel qu'il figure au certificat ; son titulaire vient
 * de la demande d'enregistrement qui l'a produit, jamais du registre.
 */
class CertificatConsoleIntegreTest extends ServiceEssai {

    private static final String RACINE = "/interne/v1/certificats/";
    private static final String SUJET = "CN=Cachet Rivière-Claire, O=Clinique Rivière-Claire, C=CA";

    @Autowired
    EmettreCertificat emettre;

    @Autowired
    RegistreCertificatsJdbc registre;

    private EnregistrementDEssai http;

    @BeforeEach
    void preparer() throws Exception {
        http = new EnregistrementDEssai(portInterne);
    }

    /** Numéro hexadécimal tel qu'un humain le lit au certificat : octets en majuscules séparés par « : ». */
    private static String commeAuCertificat(BigInteger numero) {
        byte[] octets = numero.toByteArray();
        return HexFormat.ofDelimiter(":").withUpperCase().formatHex(octets);
    }

    @Test
    void un_certificat_issu_d_une_demande_porte_son_titulaire_et_se_trouve_en_majuscules_avec_separateurs() throws Exception {
        KeyPair cle = paire();
        Reponse depot = http.deposer(depot("cachet-organisation", SUJET, demande(cle, cle), "op-console-a"));
        Reponse approbation = http.approuver(depot.texte("id"), "op-console-b");
        BigInteger numero = new BigInteger(approbation.texte("numero"), 16);

        Reponse trouve = http.lire(RACINE + commeAuCertificat(numero));
        assertThat(trouve.statut()).isEqualTo(200);
        assertThat(trouve.corps()).hasSize(1);
        JsonNode c = trouve.corps().get(0);
        assertThat(c.path("autorite").asString()).isEqualTo("signatures");
        assertThat(c.path("numero").asString()).isEqualTo(numero.toString(16));
        assertThat(c.path("profil").asString()).isEqualTo("cachet-organisation");
        assertThat(c.path("etat").asString()).isEqualTo("valide");
        assertThat(c.path("titulaire").asString()).isEqualTo(SUJET);
        assertThat(Instant.parse(c.path("fin").asString())).isAfter(Instant.parse(c.path("debut").asString()));
        assertThat(c.path("revoqueLe").isNull()).isTrue();
        assertThat(c.path("motif").isNull()).isTrue();
    }

    @Test
    void un_certificat_emis_hors_demande_n_a_pas_de_titulaire_et_sa_revocation_parait() throws Exception {
        byte[] der = emettre.emettre(new EmettreCertificat.Demande("signatures", "cachet-organisation", "CN=Hors demande, O=Essai",
                paire().getPublic()));
        BigInteger numero = ((X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der)))
                .getSerialNumber();
        Instant le = Instant.now().truncatedTo(ChronoUnit.MICROS);
        registre.inscrire("signatures", numero, new ChangementStatut("remplace", le, Optional.empty()), OptionalInt.empty());

        JsonNode c = http.lire(RACINE + numero.toString(16)).corps().get(0);
        assertThat(c.has("titulaire")).isTrue();
        assertThat(c.path("titulaire").isNull()).isTrue();
        assertThat(c.path("etat").asString()).isEqualTo("revoque");
        assertThat(c.path("motif").asString()).isEqualTo("remplace");
        assertThat(Instant.parse(c.path("revoqueLe").asString())).isEqualTo(le);
    }

    @Test
    void un_numero_inconnu_rend_404_et_un_numero_mal_forme_400_avec_un_code_stable() throws Exception {
        Reponse inconnu = http.lire(RACINE + "7f:ff:ff:ff:ff:ff:ff:fe");
        assertThat(inconnu.statut()).isEqualTo(404);
        assertThat(inconnu.texte("code")).isEqualTo("introuvable");
        Reponse malForme = http.lire(RACINE + "zz-12");
        assertThat(malForme.statut()).isEqualTo(400);
        assertThat(malForme.texte("code")).isEqualTo("parametres-invalides");
        assertThat(malForme.texte("erreur")).doesNotContain("zz-12");
    }
}
