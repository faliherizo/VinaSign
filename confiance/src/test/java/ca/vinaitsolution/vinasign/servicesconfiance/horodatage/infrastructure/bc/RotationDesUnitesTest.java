package ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.bc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ca.vinaitsolution.vinasign.servicesconfiance.CertificatsDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.JetonSoftHsm;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage.JetonImpossible;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.DemandeHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MotifRefus;
import java.math.BigInteger;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bouncycastle.asn1.cmp.PKIStatus;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.tsp.TimeStampResponse;
import org.bouncycastle.tsp.TimeStampToken;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** VS-162 : renouvellement de la clé de la TSA sans interruption ni jeton invalide. */
class RotationDesUnitesTest {

    private static final Instant MAINTENANT = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    private static final Duration USAGE = Duration.ofMinutes(90);

    static CertificatsDEssai certificats;
    static X509Certificate ancien;
    static X509Certificate nouveau;
    static RotationDesUnites rotation;

    @BeforeAll
    static void deuxUnites() throws Exception {
        certificats = new CertificatsDEssai();
        // Ancienne : valide de -2 h à +1 h, signe de -2 h à -30 min. Nouvelle : valide de -1 h à +2 h, signe de -1 h à +30 min.
        JetonSoftHsm a = new JetonSoftHsm("EC", false);
        ancien = certificats.tsa(a.paire.getPublic(), true, MAINTENANT.minus(Duration.ofHours(2)), MAINTENANT.plus(Duration.ofHours(1)));
        a.associer(ancien);
        JetonSoftHsm b = new JetonSoftHsm("EC", false);
        nouveau = certificats.tsa(b.paire.getPublic(), true, MAINTENANT.minus(Duration.ofHours(1)), MAINTENANT.plus(Duration.ofHours(2)));
        b.associer(nouveau);
        Map<String, ProtocoleRfc3161> unites = new LinkedHashMap<>();
        unites.put("ancienne", new ProtocoleRfc3161(ProtocoleRfc3161Test.POLITIQUE_ESSAI, ProtocoleRfc3161Test.ouvrir(a), List.of(ancien)));
        unites.put("nouvelle", new ProtocoleRfc3161(ProtocoleRfc3161Test.POLITIQUE_ESSAI, ProtocoleRfc3161Test.ouvrir(b), List.of(nouveau)));
        rotation = new RotationDesUnites(unites, USAGE);
    }

    private static TimeStampToken jeton(Instant instant) throws Exception {
        DemandeHorodatage demande = rotation.lire(new org.bouncycastle.tsp.TimeStampRequestGenerator()
                .generate(org.bouncycastle.asn1.nist.NISTObjectIdentifiers.id_sha256, ProtocoleRfc3161Test.empreinte("doc"))
                .getEncoded());
        TimeStampResponse reponse = new TimeStampResponse(rotation.emettre(demande, BigInteger.ONE, instant));
        assertThat(reponse.getStatus()).isEqualTo(PKIStatus.GRANTED);
        return reponse.getTimeStampToken();
    }

    @Test
    void avant_la_nouvelle_unite_l_ancienne_signe_et_son_jeton_reste_verifiable() throws Exception {
        TimeStampToken avant = jeton(MAINTENANT.minus(Duration.ofMinutes(90)));
        avant.validate(new JcaSimpleSignerInfoVerifierBuilder().build(ancien));
        assertThat(avant.getSID().getSerialNumber()).isEqualTo(ancien.getSerialNumber());
    }

    @Test
    void des_le_debut_de_la_nouvelle_unite_c_est_elle_qui_signe() throws Exception {
        TimeStampToken chevauchement = jeton(MAINTENANT.minus(Duration.ofMinutes(45)));
        chevauchement.validate(new JcaSimpleSignerInfoVerifierBuilder().build(nouveau));
        assertThat(jeton(MAINTENANT).getSID().getSerialNumber()).isEqualTo(nouveau.getSerialNumber());
    }

    @Test
    void hors_de_toute_periode_d_usage_aucun_jeton_n_est_signe() throws Exception {
        DemandeHorodatage demande = new DemandeHorodatage(ProtocoleRfc3161Test.SHA256, ProtocoleRfc3161Test.empreinte("doc"),
                Optional.empty(), false, Optional.empty(), false);
        assertThatThrownBy(() -> rotation.emettre(demande, BigInteger.ONE, MAINTENANT.plus(Duration.ofMinutes(30))))
                .isInstanceOf(JetonImpossible.class).hasRootCauseMessage("Aucune unité d'horodatage en période d'usage.");
        assertThat(new TimeStampResponse(rotation.refuser(MotifRefus.TEMPS_INDISPONIBLE)).getStatus()).isEqualTo(PKIStatus.REJECTION);
    }

    @Test
    void une_periode_d_usage_aussi_longue_que_la_validite_empeche_le_demarrage() throws Exception {
        JetonSoftHsm c = new JetonSoftHsm("EC", false);
        X509Certificate court = certificats.tsa(c.paire.getPublic(), true, MAINTENANT, MAINTENANT.plus(USAGE));
        c.associer(court);
        var unite = new ProtocoleRfc3161(ProtocoleRfc3161Test.POLITIQUE_ESSAI, ProtocoleRfc3161Test.ouvrir(c), List.of(court));
        assertThatThrownBy(() -> new RotationDesUnites(Map.of("courte", unite), USAGE))
                .hasMessageContaining("doit finir avant la fin de validité");
    }
}
