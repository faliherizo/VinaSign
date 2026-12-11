package ca.vinaitsolution.vinasign.servicesconfiance.journal.infrastructure;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.tsp.TimeStampToken;
import tools.jackson.databind.JsonNode;

/**
 * Ce que ferait un auditeur avec la seule description d'un export signé (VS-155) : aucun code de production de
 * VinaSign n'est appelé ici. Empreintes recalculées depuis la forme canonique déclarée ; jetons vérifiés par Bouncy
 * Castle avec le certificat de TSA de l'export, lui-même vérifié par l'AC que l'auditeur tient pour ancre.
 */
public final class VerificateurIndependant {

    private VerificateurIndependant() {
    }

    public static String sha256(String texte) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texte.getBytes(StandardCharsets.UTF_8)));
    }

    /** Empreinte d'une entrée : rang|microsecondes|operation|acteur|objet|details triés cle=valeur;…|precedente. */
    public static String empreinteEntree(JsonNode e) throws Exception {
        long micro = ChronoUnit.MICROS.between(Instant.EPOCH, Instant.parse(e.get("instant").asString()));
        String details = e.get("details").propertyStream().sorted(Map.Entry.comparingByKey())
                .map(d -> d.getKey() + "=" + d.getValue().asString()).collect(Collectors.joining(";"));
        return sha256(String.join("|", e.get("rang").asString(), Long.toString(micro), e.get("operation").asString(),
                e.get("acteur").asString(), e.get("objet").asString(), details, e.get("precedente").asString()));
    }

    /** Forme canonique du sceau : format|premier rang|précédente|dernier rang|tête|rang:tête des ancrages. */
    public static String formeSceau(JsonNode export) {
        JsonNode entrees = export.get("entrees");
        JsonNode premiere = entrees.get(0);
        JsonNode derniere = entrees.get(entrees.size() - 1);
        List<String> points = new ArrayList<>();
        export.get("ancrages").forEach(a -> points.add(a.get("rang").asString() + ":" + a.get("tete").asString()));
        return String.join("|", export.get("format").asString(), premiere.get("rang").asString(), premiere.get("precedente").asString(),
                derniere.get("rang").asString(), derniere.get("empreinte").asString(), String.join(",", points));
    }

    /**
     * Vérifie un jeton RFC 3161 (base64) : messageImprint égal à l'empreinte hexadécimale attendue, signature par le
     * certificat de TSA de l'export, ce certificat signé par l'ancre. Rend l'instant attesté.
     */
    public static Instant verifierJeton(String jetonBase64, String empreinteHex, JsonNode certificatsTsa, X509Certificate ancre)
            throws Exception {
        TimeStampToken jeton = new TimeStampToken(new CMSSignedData(Base64.getDecoder().decode(jetonBase64)));
        if (!java.util.Arrays.equals(jeton.getTimeStampInfo().getMessageImprintDigest(), HexFormat.of().parseHex(empreinteHex))) {
            throw new IllegalStateException("messageImprint différent");
        }
        CertificateFactory fabrique = CertificateFactory.getInstance("X.509");
        X509Certificate tsa = (X509Certificate) fabrique.generateCertificate(
                new ByteArrayInputStream(Base64.getDecoder().decode(certificatsTsa.get(0).asString())));
        tsa.verify(ancre.getPublicKey());
        jeton.validate(new JcaSimpleSignerInfoVerifierBuilder().build(new X509CertificateHolder(tsa.getEncoded())));
        return jeton.getTimeStampInfo().getGenTime().toInstant();
    }
}
