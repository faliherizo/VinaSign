package ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.security.cert.CRLReason;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import ca.vinaitsolution.vinasign.servicesconfiance.CrlDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.application.port.ArchiveCrl.NumeroCrlPris;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CertificatRevoque;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.CrlPubliee;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.Emission;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.ProfilCertificat;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.domain.UsageCle;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.ArchiveCrlJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.autorite.infrastructure.jdbc.RegistreCertificatsJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.ChainePem;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;

/** VS-181 : CRL de l'AC « Signatures » d'essai, des révocations du registre jusqu'au point de distribution public. */
class CrlIntegreTest extends ServiceEssai {

    private static final ProfilCertificat TSA = new ProfilCertificat("tsa", false, OptionalInt.empty(),
            Set.of(UsageCle.SIGNATURE_NUMERIQUE), List.of(ProfilCertificat.HORODATAGE), true, Optional.empty(),
            Duration.ofDays(1), false);

    @Autowired
    ApplicationContext contexte;
    @Autowired
    ArchiveCrlJdbc archive;
    @Autowired
    RegistreCertificatsJdbc registre;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ConnecteurPublic connecteurPublic;

    private BigInteger inscrire(String autorite, Instant debut, Instant fin) {
        BigInteger numero = new BigInteger(126, new SecureRandom()).setBit(125);
        registre.inscrire(autorite, new Emission(TSA, "CN=x", numero, debut, fin));
        return numero;
    }

    private void revoquer(BigInteger numero, Instant le, String motif) {
        jdbc.update("update certificat_emis set revoque_le = ?, motif_revocation = ? where numero = ?",
                Timestamp.from(le), motif, numero.toString(16));
    }

    private HttpResponse<byte[]> public_(String chemin) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://localhost:" + connecteurPublic.port() + chemin)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    @Test
    void seuls_les_certificats_revoques_et_non_expires_de_l_ac_entrent_dans_la_crl() {
        Instant maintenant = Instant.now().truncatedTo(ChronoUnit.MICROS);
        BigInteger revoque = inscrire("signatures", maintenant.minusSeconds(60), maintenant.plus(Duration.ofDays(1)));
        BigInteger expire = inscrire("signatures", maintenant.minus(Duration.ofDays(2)), maintenant.minusSeconds(1));
        BigInteger bon = inscrire("signatures", maintenant.minusSeconds(60), maintenant.plus(Duration.ofDays(1)));
        BigInteger autreAc = inscrire("infrastructure", maintenant.minusSeconds(60), maintenant.plus(Duration.ofDays(1)));
        revoquer(revoque, maintenant.minusSeconds(30), "compromission-cle");
        revoquer(expire, maintenant.minus(Duration.ofDays(1)), "remplace");
        revoquer(autreAc, maintenant.minusSeconds(30), "remplace");
        assertThat(registre.revoques("signatures", maintenant)).contains(new CertificatRevoque(revoque, maintenant.minusSeconds(30), 1))
                .extracting(CertificatRevoque::numero).doesNotContain(expire, bon, autreAc);
        assertThat(registre.revoques("infrastructure", maintenant)).extracting(CertificatRevoque::numero).contains(autreAc);
    }

    @Test
    void la_crl_publiee_est_servie_signee_par_l_ac_au_point_de_distribution_public() throws Exception {
        Instant maintenant = Instant.now();
        BigInteger revoque = inscrire("signatures", maintenant.minusSeconds(60), maintenant.plus(Duration.ofDays(1)));
        revoquer(revoque, maintenant.minusSeconds(30), "suspension");
        CrlPubliee crl = CrlDEssai.publier(contexte, "signatures");

        HttpResponse<byte[]> reponse = public_("/crl/signatures.crl");
        assertThat(reponse.statusCode()).isEqualTo(200);
        assertThat(reponse.headers().firstValue("Content-Type")).hasValue("application/pkix-crl");
        assertThat(reponse.headers().firstValue("Cache-Control")).hasValue("no-cache");
        X509CRL servie = CrlDEssai.lire(reponse.body());
        X509Certificate ac = ChainePem.lire(CERTIFICATS.fichier("ac-signatures.pem")).get(0);
        servie.verify(ac.getPublicKey());
        assertThat(servie.getIssuerX500Principal()).isEqualTo(ac.getSubjectX500Principal());
        assertThat(servie.getNextUpdate().toInstant()).isEqualTo(crl.fin().truncatedTo(ChronoUnit.SECONDS));
        assertThat(servie.getRevokedCertificate(revoque).getRevocationReason()).isEqualTo(CRLReason.CERTIFICATE_HOLD);
        assertThat(archive.derniere("signatures")).hasValueSatisfying(d -> assertThat(d.numero()).isEqualTo(crl.numero()));
        assertThat(jdbc.queryForObject("select count(*) from journal_operation where operation = 'crl-publiee' and objet = ?",
                Integer.class, "crl:signatures." + crl.numero())).isEqualTo(1);
    }

    @Test
    void les_numeros_croissent_et_l_archive_refuse_un_numero_deja_pris_ou_toute_modification() {
        CrlPubliee premiere = CrlDEssai.publier(contexte, "signatures");
        CrlPubliee suivante = CrlDEssai.publier(contexte, "signatures");
        assertThat(suivante.numero()).isEqualTo(premiere.numero() + 1);
        assertThatThrownBy(() -> archive.enregistrer("signatures", suivante, new byte[] { 1 })).isInstanceOf(NumeroCrlPris.class)
                .hasMessageContaining("signatures");
        assertThatThrownBy(() -> jdbc.update("update crl_publiee set der = ? where autorite = 'signatures'", new byte[] { 1 }))
                .hasMessageContaining("ajout seulement");
        assertThatThrownBy(() -> jdbc.update("delete from crl_publiee")).hasMessageContaining("ajout seulement");
    }

    @Test
    void une_ac_sans_crl_repond_404() throws Exception {
        assertThat(archive.derniere("inconnue")).isEmpty();
        assertThat(archive.courante("inconnue")).isEmpty();
        assertThat(public_("/crl/inconnue.crl").statusCode()).isEqualTo(404);
    }
}
