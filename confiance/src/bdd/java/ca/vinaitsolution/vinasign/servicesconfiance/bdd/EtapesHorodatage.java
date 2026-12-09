package ca.vinaitsolution.vinasign.servicesconfiance.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import ca.vinaitsolution.vinasign.servicesconfiance.ChronyDEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.ServiceEssai;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.HorlogeSurveillee;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.ExigenceSynchronisation;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.JournalHorlogeConsigne;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.chrony.ReleveurChronyc;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.infrastructure.jdbc.ConservationRelevesJdbc;
import ca.vinaitsolution.vinasign.servicesconfiance.journal.application.ConsignerOperation;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.infrastructure.web.ConnecteurPublic;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.Horodater;
import ca.vinaitsolution.vinasign.servicesconfiance.commun.application.port.NumerosDeSerie;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.application.port.ProtocoleHorodatage;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.MesureHorloge;
import ca.vinaitsolution.vinasign.servicesconfiance.horodatage.domain.PolitiqueHorodatage;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.cmp.PKIFailureInfo;
import org.bouncycastle.asn1.cmp.PKIStatus;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.oiw.OIWObjectIdentifiers;
import org.bouncycastle.tsp.TimeStampRequestGenerator;
import org.bouncycastle.tsp.TimeStampResponse;
import org.springframework.beans.factory.annotation.Autowired;

public class EtapesHorodatage {

    private static final Map<String, Integer> CODES = Map.of("badAlg", PKIFailureInfo.badAlg, "badDataFormat",
            PKIFailureInfo.badDataFormat, "unacceptedPolicy", PKIFailureInfo.unacceptedPolicy, "unacceptedExtension",
            PKIFailureInfo.unacceptedExtension, "timeNotAvailable", PKIFailureInfo.timeNotAvailable);

    @Autowired
    ConnecteurPublic connecteurPublic;

    @Autowired
    PolitiqueHorodatage politique;

    @Autowired
    ProtocoleHorodatage protocole;

    @Autowired
    NumerosDeSerie numeros;

    @Autowired
    Clock horloge;

    private byte[] document = "document".getBytes(StandardCharsets.UTF_8);
    private byte[] reponse;
    private Horodater tsaSousHorloge;
    private ChronyDEssai chrony;
    private HorlogeSurveillee surveillee;
    private Duration avance = Duration.ZERO;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    ConsignerOperation consigner;

    private static byte[] demande(ASN1ObjectIdentifier algorithme, byte[] empreinte, String politique, boolean extension)
            throws Exception {
        TimeStampRequestGenerator generateur = new TimeStampRequestGenerator();
        generateur.setCertReq(true);
        if (politique != null) {
            generateur.setReqPolicy(new ASN1ObjectIdentifier(politique));
        }
        if (extension) {
            generateur.addExtension(new ASN1ObjectIdentifier("1.2.3.4"), false, new byte[] {5, 0});
        }
        return generateur.generate(algorithme, empreinte, BigInteger.valueOf(System.nanoTime())).getEncoded();
    }

    private byte[] sha256Conforme() throws Exception {
        return demande(NISTObjectIdentifiers.id_sha256, MessageDigest.getInstance("SHA-256").digest(document), null, false);
    }

    private byte[] envoyer(byte[] corps) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + connecteurPublic.port() + "/tsa"))
                .header("Content-Type", "application/timestamp-query").POST(HttpRequest.BodyPublishers.ofByteArray(corps)).build(),
                HttpResponse.BodyHandlers.ofByteArray()).body();
    }

    @Etantdonné("le document {string}")
    public void leDocument(String texte) {
        document = texte.getBytes(StandardCharsets.UTF_8);
    }

    @Quand("un outil de signature demande un jeton SHA-256 au connecteur public")
    public void demanderJeton() throws Exception {
        reponse = envoyer(sha256Conforme());
    }

    @Quand("un outil de signature envoie {string}")
    public void envoyerNonConforme(String nature) throws Exception {
        byte[] corps = switch (nature) {
            case "une demande SHA-1" -> demande(OIWObjectIdentifiers.idSHA1, new byte[20], null, false);
            case "un corps illisible" -> "n'importe quoi".getBytes(StandardCharsets.UTF_8);
            case "une demande sous une autre politique" -> demande(NISTObjectIdentifiers.id_sha256, new byte[32], "1.2.3.4.5", false);
            case "une demande avec extension" -> demande(NISTObjectIdentifiers.id_sha256, new byte[32], null, true);
            default -> throw new IllegalArgumentException("Demande inconnue du scénario : " + nature);
        };
        reponse = envoyer(corps);
    }

    @Etantdonné("une horloge mesurée à {int} ms de UTC")
    public void horlogeMesuree(int ecartMs) {
        tsaSousHorloge = new Horodater(politique, () -> new MesureHorloge(horloge.instant(), Optional.of(Duration.ofMillis(ecartMs))),
                protocole, numeros);
    }

    @Etantdonné("une horloge dont l'écart à UTC n'est pas mesuré, hors laboratoire")
    public void horlogeNonMesuree() {
        PolitiqueHorodatage production = new PolitiqueHorodatage(politique.oid(), politique.algorithmesAcceptes(),
                politique.exactitude(), politique.tolerance(), false);
        tsaSousHorloge = new Horodater(production, () -> new MesureHorloge(horloge.instant(), Optional.empty()), protocole, numeros);
    }

    @Etantdonné("chrony synchronisé sur {int} sources NTS avec une borne d'erreur de {int} ms")
    public void chronySynchronise(int sources, int borneMs) {
        // Décalage de 2 µs du faux chronyc : la dispersion porte le reste de la borne.
        chrony = ChronyDEssai.synchronisee(sources, BigDecimal.valueOf(borneMs).movePointLeft(3).toPlainString());
        avance = Duration.ZERO;
        Clock reglable = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                throw new UnsupportedOperationException();
            }

            @Override
            public Instant instant() {
                return horloge.instant().plus(avance);
            }
        };
        PolitiqueHorodatage production = new PolitiqueHorodatage(politique.oid(), politique.algorithmesAcceptes(),
                politique.exactitude(), politique.tolerance(), false);
        surveillee = new HorlogeSurveillee(new HorlogeSurveillee.Sources(new ReleveurChronyc(chrony.chronyc, Duration.ofSeconds(5), reglable),
                new ConservationRelevesJdbc(jdbc), new JournalHorlogeConsigne(consigner)),
                new ExigenceSynchronisation(3, Duration.ofMinutes(1)), production, reglable);
        tsaSousHorloge = new Horodater(production, surveillee, protocole, numeros);
    }

    @Quand("l'horloge de la TSA est relevée")
    public void relever() {
        surveillee.surveiller();
    }

    @Quand("chronyc ne répond plus pendant plus d'une minute")
    public void chronycMuet() {
        chrony.muet();
        avance = Duration.ofSeconds(61);
        surveillee.surveiller();
    }

    @Alors("le dernier relevé conservé compte {int} sources NTS")
    public void releveConserve(int sources) {
        assertThat(jdbc.sql("select sources_authentifiees from releve_horloge order by id desc limit 1").query(Integer.class).single())
                .isEqualTo(sources);
    }

    @Alors("l'alerte d'horloge est consignée au journal avec l'écart {string}")
    public void alerteConsignee(String ecart) {
        Map<String, Object> derniere = jdbc.sql("select operation, details from journal_operation order by rang desc limit 1")
                .query().singleRow();
        assertThat(derniere).containsEntry("operation", "horloge-hors-tolerance").containsEntry("details", "ecart=" + ecart);
    }

    @Quand("la TSA traite une demande SHA-256 conforme")
    public void traiter() throws Exception {
        reponse = tsaSousHorloge.repondre(sha256Conforme());
    }

    @Alors("le jeton est accordé sous la politique de VinaSign Time")
    public void accorde() throws Exception {
        TimeStampResponse jeton = new TimeStampResponse(reponse);
        assertThat(jeton.getStatus()).isEqualTo(PKIStatus.GRANTED);
        assertThat(jeton.getTimeStampToken().getTimeStampInfo().getPolicy().getId()).isEqualTo(ServiceEssai.POLITIQUE);
    }

    @Alors("OpenSSL vérifie le jeton avec la seule AC d'essai")
    public void openssl() throws Exception {
        Path dossier = Files.createTempDirectory("bdd-tsa");
        Files.write(dossier.resolve("document"), document);
        Files.write(dossier.resolve("reponse.tsr"), reponse);
        Process p = new ProcessBuilder("openssl", "ts", "-verify", "-data", dossier.resolve("document").toString(), "-in",
                dossier.resolve("reponse.tsr").toString(), "-CAfile", ServiceEssai.CERTIFICATS.fichier("ac.pem").toString())
                .redirectErrorStream(true).start();
        String sortie = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(p.waitFor()).as(sortie).isZero();
        assertThat(sortie).contains("Verification: OK");
    }

    @Alors("la TSA refuse avec le code {string}")
    public void refus(String code) throws Exception {
        TimeStampResponse refus = new TimeStampResponse(reponse);
        assertThat(refus.getStatus()).isEqualTo(PKIStatus.REJECTION);
        assertThat(refus.getFailInfo().intValue()).isEqualTo(CODES.get(code));
    }
}
