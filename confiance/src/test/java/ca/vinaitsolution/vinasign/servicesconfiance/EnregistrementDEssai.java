package ca.vinaitsolution.vinasign.servicesconfiance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder;

/**
 * Autorité d'enregistrement d'essai (VS-172) : demandes PKCS#10 (bonnes ou dont la signature ne prouve pas la possession)
 * et appels de l'API interne, comme la plateforme les fait, par le client mTLS autorisé.
 */
public final class EnregistrementDEssai {

    public static final ObjectMapper JSON = new ObjectMapper();
    public static final String RACINE = "/interne/v1/enregistrement";

    private final HttpClient client;
    private final int port;

    public EnregistrementDEssai(int port) throws Exception {
        this.client = ServiceEssai.CERTIFICATS.client(ServiceEssai.CERTIFICATS.autorise);
        this.port = port;
    }

    public record Reponse(int statut, JsonNode corps) {
        public String texte(String champ) {
            return corps.path(champ).asText(null);
        }
    }

    public static KeyPair paire() throws Exception {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("EC");
        generateur.initialize(new ECGenParameterSpec("secp256r1"));
        return generateur.generateKeyPair();
    }

    /** Demande PKCS#10 en base64 : portant la clé de {@code porteur}, signée par la clé de {@code signataire}. */
    public static String demande(KeyPair porteur, KeyPair signataire) throws Exception {
        return Base64.getEncoder().encodeToString(new JcaPKCS10CertificationRequestBuilder(new X500Name("CN=Rédigé par le porteur"),
                porteur.getPublic()).build(new JcaContentSignerBuilder("SHA256withECDSA").build(signataire.getPrivate())).getEncoded());
    }

    public static Map<String, Object> depot(String profil, String sujet, String demande, String demandeur) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("autorite", "signatures");
        corps.put("profil", profil);
        corps.put("sujet", sujet);
        corps.put("demandePkcs10", demande);
        corps.put("demandeur", demandeur);
        return corps;
    }

    public Reponse deposer(Map<String, Object> depot) throws Exception {
        return poster(RACINE + "/demandes", depot);
    }

    public Reponse approuver(String id, String approbateur) throws Exception {
        return poster(RACINE + "/demandes/" + id + "/approbation", Map.of("approbateur", approbateur));
    }

    public Reponse refuser(String id, String approbateur, String motif) throws Exception {
        return poster(RACINE + "/demandes/" + id + "/refus", Map.of("approbateur", approbateur, "motif", motif));
    }

    public Reponse lire(String chemin) throws Exception {
        return reponse(client.send(HttpRequest.newBuilder(uri(chemin)).build(), HttpResponse.BodyHandlers.ofString()));
    }

    public Reponse poster(String chemin, Object corps) throws Exception {
        return reponse(client.send(HttpRequest.newBuilder(uri(chemin)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(corps))).build(), HttpResponse.BodyHandlers.ofString()));
    }

    private URI uri(String chemin) {
        return URI.create("https://localhost:" + port + chemin);
    }

    private static Reponse reponse(HttpResponse<String> r) throws Exception {
        return new Reponse(r.statusCode(), r.body().isEmpty() ? JSON.createObjectNode() : JSON.readTree(r.body()));
    }
}
