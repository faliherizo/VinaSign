package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.JetonSoftHsm;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.application.port.NumerosDeSerie;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.pkcs11.ClePkcs11;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.Horodater;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MesureHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.bc.ProtocoleRfc3161;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.bc.RotationDesUnites;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bouncycastle.asn1.cmp.PKIFailureInfo;
import org.bouncycastle.asn1.cmp.PKIStatus;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.tsp.TimeStampRequestGenerator;
import org.bouncycastle.tsp.TimeStampResponse;
import org.springframework.beans.factory.annotation.Autowired;

/** VS-162 : deux unités d'horodatage dont les périodes d'usage (90 min) se chevauchent. */
public class EtapesRenouvellementTsa {

    private static final byte[] DOCUMENT = "contrat renouvelé".getBytes(StandardCharsets.UTF_8);

    @Autowired
    PolitiqueHorodatage politique;

    @Autowired
    NumerosDeSerie numeros;

    private final Instant maintenant = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    private X509Certificate ancien;
    private X509Certificate nouveau;
    private RotationDesUnites rotation;
    private final List<byte[]> reponses = new ArrayList<>();

    private X509Certificate unite(JetonSoftHsm jeton, int debutMin, int finMin) throws Exception {
        X509Certificate certificat = ServiceEssai.CERTIFICATS.tsa(jeton.paire.getPublic(), true,
                maintenant.plus(Duration.ofMinutes(debutMin)), maintenant.plus(Duration.ofMinutes(finMin)));
        jeton.associer(certificat);
        return certificat;
    }

    @Etantdonné("une ancienne unité d'horodatage qui signe de -2 h à -30 min et une nouvelle qui signe de -1 h à +30 min")
    public void deuxUnites() throws Exception {
        JetonSoftHsm a = new JetonSoftHsm("EC", false);
        JetonSoftHsm b = new JetonSoftHsm("EC", false);
        ancien = unite(a, -120, 60);
        nouveau = unite(b, -60, 120);
        Map<String, ProtocoleRfc3161> unites = new LinkedHashMap<>();
        unites.put("ancienne", new ProtocoleRfc3161(politique, ouvrir(a), List.of(ancien)));
        unites.put("nouvelle", new ProtocoleRfc3161(politique, ouvrir(b), List.of(nouveau)));
        rotation = new RotationDesUnites(unites, Duration.ofMinutes(90));
    }

    private static ClePkcs11 ouvrir(JetonSoftHsm jeton) {
        return ClePkcs11.ouvrir(jeton.configuration, JetonSoftHsm.PIN.toCharArray(), jeton.etiquette);
    }

    private byte[] horodater(int decalageMin) throws Exception {
        Instant instant = maintenant.plus(Duration.ofMinutes(decalageMin));
        Horodater tsa = new Horodater(politique, () -> new MesureHorloge(instant, Optional.of(Duration.ZERO)), rotation, numeros);
        TimeStampRequestGenerator demandes = new TimeStampRequestGenerator();
        demandes.setCertReq(true);
        return tsa.repondre(demandes.generate(NISTObjectIdentifiers.id_sha256, MessageDigest.getInstance("SHA-256").digest(DOCUMENT),
                BigInteger.valueOf(System.nanoTime())).getEncoded());
    }

    @Quand("la TSA horodate une demande à -90 min, à -45 min et maintenant")
    public void troisJetons() throws Exception {
        for (int decalage : new int[] {-90, -45, 0}) {
            reponses.add(horodater(decalage));
        }
    }

    @Quand("la TSA traite une demande conforme à +45 min")
    public void apresTouteUsage() throws Exception {
        reponses.add(horodater(45));
    }

    @Alors("OpenSSL vérifie chacun des jetons avec la seule AC d'essai")
    public void openssl() throws Exception {
        Path dossier = Files.createTempDirectory("bdd-renouvellement");
        Files.write(dossier.resolve("document"), DOCUMENT);
        for (byte[] reponse : reponses) {
            Files.write(dossier.resolve("reponse.tsr"), reponse);
            Process p = new ProcessBuilder("openssl", "ts", "-verify", "-data", dossier.resolve("document").toString(), "-in",
                    dossier.resolve("reponse.tsr").toString(), "-CAfile", ServiceEssai.CERTIFICATS.fichier("ac.pem").toString())
                    .redirectErrorStream(true).start();
            String sortie = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertThat(p.waitFor()).as(sortie).isZero();
            assertThat(sortie).contains("Verification: OK");
        }
    }

    @Alors("le jeton de -90 min est signé par l'ancienne unité, les deux autres par la nouvelle")
    public void signataires() throws Exception {
        List<BigInteger> series = new ArrayList<>();
        for (byte[] reponse : reponses) {
            series.add(new TimeStampResponse(reponse).getTimeStampToken().getSID().getSerialNumber());
        }
        assertThat(series).containsExactly(ancien.getSerialNumber(), nouveau.getSerialNumber(), nouveau.getSerialNumber());
    }

    @Alors("la TSA refuse avec le code {string} faute d'unité en service")
    public void refus(String code) throws Exception {
        TimeStampResponse refus = new TimeStampResponse(reponses.get(0));
        assertThat(refus.getStatus()).isEqualTo(PKIStatus.REJECTION);
        assertThat(refus.getFailInfo().intValue()).isEqualTo(Map.of("systemFailure", PKIFailureInfo.systemFailure).get(code));
    }
}
