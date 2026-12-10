package ca.vinaitsolution.vinasign.confiance;

import ca.vinaitsolution.vinasign.signature.cle.Certificats;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsParameters;
import com.sun.net.httpserver.HttpsServer;
import java.io.FileOutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequest;

/**
 * Connecteur interne d'essai de l'autorité d'enregistrement (VS-172), en HTTPS avec certificat client exigé (mTLS),
 * comme le connecteur interne des services de confiance. Les demandes reçues sont gardées telles quelles ; l'essai
 * décide à la place d'un opérateur (approbation avec émission sur la clé de la demande PKCS#10, refus motivé).
 */
public final class AutoriteEnregistrementDEssai {

    public static final String MOT_DE_PASSE = "essai-mtls";
    private static final ObjectMapper JSON = new ObjectMapper();

    /** Demande reçue : corps tel que déposé et sa vue courante (état, motif, certificat). */
    public record Recue(JsonNode depot, Map<String, Object> vue) {
    }

    private final HttpsServer serveur;
    private final KeyPair ac = Certificats.paire("RSA");
    public final Path magasinClient;
    public final Path magasinConfiance;
    public final Map<UUID, Recue> demandes = new ConcurrentHashMap<>();
    /** Demandes de certificat individuel reçues (VS-173), dans l'ordre. */
    public final List<JsonNode> individuelles = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Statut à rendre à la prochaine demande individuelle (ex. 422) ; 0 : émettre. */
    public volatile int refusIndividuel;
    /** Émet le certificat individuel sur une autre clé que celle de la demande. */
    public volatile boolean autreCleIndividuelle;
    /** Motifs de refus servis aux opérateurs, comme le référentiel de l'autorité. */
    public static final List<Map<String, Object>> MOTIFS = List.of(
            Map.of("code", "identite-non-verifiee", "libelles", Map.of("fr", "Identité non vérifiée", "en", "Identity not verified"), "ordre", 1),
            Map.of("code", "documents-incomplets", "libelles", Map.of("fr", "Documents incomplets", "en", "Incomplete documents"), "ordre", 2));
    /** Décisions reçues des opérateurs, par demande : approbateur et, pour un refus, motif. */
    public final Map<UUID, JsonNode> decisions = new ConcurrentHashMap<>();

    public AutoriteEnregistrementDEssai(Path dossier) throws Exception {
        KeyPair cleServeur = Certificats.paire("EC");
        KeyPair cleClient = Certificats.paire("EC");
        X509Certificate serveurX509 = certificat("CN=localhost", cleServeur, true);
        X509Certificate clientX509 = certificat("CN=plateforme-essai", cleClient, false);
        magasinClient = magasin(dossier.resolve("client.p12"), "client", cleClient, clientX509);
        magasinConfiance = magasin(dossier.resolve("confiance.p12"), "serveur", null, serveurX509);
        SSLContext tls = SSLContext.getInstance("TLS");
        KeyManagerFactory cles = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        cles.init(charger(magasin(dossier.resolve("serveur.p12"), "serveur", cleServeur, serveurX509)), MOT_DE_PASSE.toCharArray());
        TrustManagerFactory ancres = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        ancres.init(charger(magasin(dossier.resolve("clients.p12"), "client", null, clientX509)));
        tls.init(cles.getKeyManagers(), ancres.getTrustManagers(), null);
        serveur = HttpsServer.create(new InetSocketAddress("localhost", 0), 0);
        serveur.setHttpsConfigurator(new HttpsConfigurator(tls) {
            @Override
            public void configure(HttpsParameters p) {
                var parametres = tls.getDefaultSSLParameters();
                parametres.setNeedClientAuth(true);
                p.setSSLParameters(parametres);
            }
        });
        serveur.createContext("/interne/v1/enregistrement/demandes", this::repondre);
        serveur.createContext("/interne/v1/enregistrement/certificats-individuels", this::emettreIndividuel);
        serveur.createContext("/interne/v1/enregistrement/motifs-refus", e -> {
            try (e) {
                envoyerListe(e, MOTIFS);
            }
        });
        serveur.start();
    }

    public String url() {
        return "https://localhost:" + serveur.getAddress().getPort();
    }

    public void arreter() {
        serveur.stop(0);
    }

    /** Demandes déposées pour ce sujet. */
    public List<UUID> pour(String sujet) {
        return demandes.entrySet().stream().filter(e -> e.getValue().depot().get("sujet").asString().equals(sujet)).map(Map.Entry::getKey).toList();
    }

    /** Approuve en émettant, par l'AC d'essai, un certificat de cette durée sur la clé publique de la demande PKCS#10. */
    public X509Certificate approuver(UUID id, Duration validite) throws Exception {
        Recue recue = demandes.get(id);
        JcaPKCS10CertificationRequest csr = new JcaPKCS10CertificationRequest(Base64.getDecoder().decode(recue.depot().get("demandePkcs10").asString()));
        Instant debut = Instant.now().minusSeconds(60);
        X509Certificate emis = new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(new X500Name("CN=AC Vina d'essai"),
                BigInteger.valueOf(System.nanoTime()), java.util.Date.from(debut), java.util.Date.from(debut.plus(validite)),
                new X500Name(recue.depot().get("sujet").asString()), csr.getPublicKey()).build(new JcaContentSignerBuilder("SHA256withRSA").build(ac.getPrivate())));
        recue.vue().put("etat", "approuvee");
        recue.vue().put("certificat", Map.of("numero", emis.getSerialNumber().toString(16), "certificat", Base64.getEncoder().encodeToString(emis.getEncoded())));
        return emis;
    }

    public void refuser(UUID id, String motif) {
        demandes.get(id).vue().put("etat", "refusee");
        demandes.get(id).vue().put("motif", motif);
    }

    /** Fait répondre à la consultation un état que la plateforme ne connaît pas. */
    public void forcerEtat(UUID id, String etat) {
        demandes.get(id).vue().put("etat", etat);
    }

    /** La demande PKCS#10 déposée est signée par la clé qu'elle porte (preuve de possession). */
    public static boolean signee(JsonNode depot) throws Exception {
        PKCS10CertificationRequest csr = new PKCS10CertificationRequest(Base64.getDecoder().decode(depot.get("demandePkcs10").asString()));
        return csr.isSignatureValid(new JcaContentVerifierProviderBuilder().build(csr.getSubjectPublicKeyInfo()));
    }

    private void repondre(HttpExchange echange) throws java.io.IOException {
        try (echange) {
            String chemin = echange.getRequestURI().getPath();
            if ("POST".equals(echange.getRequestMethod()) && (chemin.endsWith("/approbation") || chemin.endsWith("/refus"))) {
                try {
                    decider(echange, chemin);
                } catch (java.io.IOException | RuntimeException e) {
                    throw e;
                } catch (Exception e) {
                    throw new java.io.IOException(e);
                }
                return;
            }
            if ("POST".equals(echange.getRequestMethod())) {
                JsonNode depot = JSON.readTree(echange.getRequestBody());
                UUID id = UUID.randomUUID();
                Map<String, Object> vue = new LinkedHashMap<>(Map.of("id", id.toString(), "etat", "en-attente"));
                demandes.put(id, new Recue(depot, vue));
                envoyer(echange, 201, vue);
                return;
            }
            Recue recue = demandes.get(UUID.fromString(chemin.substring(chemin.lastIndexOf('/') + 1)));
            if (recue == null) {
                envoyer(echange, 404, Map.of("erreur", "Demande introuvable."));
                return;
            }
            envoyer(echange, 200, recue.vue());
        }
    }

    /** Décision d'un opérateur par HTTP, avec les contrôles de l'autorité : deux personnes, une seule décision, motif connu. */
    private void decider(HttpExchange echange, String chemin) throws Exception {
        String[] segments = chemin.split("/");
        UUID id = UUID.fromString(segments[segments.length - 2]);
        Recue recue = demandes.get(id);
        JsonNode decision = JSON.readTree(echange.getRequestBody());
        if (recue == null) {
            envoyer(echange, 404, Map.of("erreur", "Demande introuvable."));
        } else if (decision.get("approbateur").asString().equals(recue.depot().get("demandeur").asString())) {
            envoyer(echange, 403, Map.of("erreur", "L'approbateur doit différer du demandeur."));
        } else if (!"en-attente".equals(recue.vue().get("etat"))) {
            envoyer(echange, 409, Map.of("erreur", "Demande déjà décidée."));
        } else if (chemin.endsWith("/refus") && MOTIFS.stream().noneMatch(m -> m.get("code").equals(decision.path("motif").asString()))) {
            envoyer(echange, 422, Map.of("erreur", "Motif inconnu."));
        } else {
            decisions.put(id, decision);
            if (chemin.endsWith("/refus")) {
                refuser(id, decision.get("motif").asString());
                envoyer(echange, 200, recue.vue());
            } else {
                X509Certificate emis = approuver(id, Duration.ofDays(400));
                envoyer(echange, 200, Map.of("numero", emis.getSerialNumber().toString(16), "certificat", Base64.getEncoder().encodeToString(emis.getEncoded())));
            }
        }
    }

    /** Émission individuelle sans opérateur : certificat d'une heure sur la clé de la demande, sauf refus demandé. */
    private void emettreIndividuel(HttpExchange echange) throws java.io.IOException {
        try (echange) {
            JsonNode demande = JSON.readTree(echange.getRequestBody());
            individuelles.add(demande);
            if (refusIndividuel != 0) {
                envoyer(echange, refusIndividuel, Map.of("erreur", "Vérification d'identité trop ancienne."));
                return;
            }
            JcaPKCS10CertificationRequest csr = new JcaPKCS10CertificationRequest(Base64.getDecoder().decode(demande.get("demandePkcs10").asString()));
            java.security.PublicKey cle = autreCleIndividuelle ? Certificats.paire("EC").getPublic() : csr.getPublicKey();
            Instant debut = Instant.now().minusSeconds(60);
            X509Certificate emis = new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(new X500Name("CN=AC Vina d'essai"),
                    BigInteger.valueOf(System.nanoTime()), java.util.Date.from(debut), java.util.Date.from(debut.plus(Duration.ofHours(1))),
                    new X500Name(demande.get("sujet").asString()), cle).build(new JcaContentSignerBuilder("SHA256withRSA").build(ac.getPrivate())));
            envoyer(echange, 201, Map.of("numero", emis.getSerialNumber().toString(16), "certificat", Base64.getEncoder().encodeToString(emis.getEncoded())));
        } catch (java.io.IOException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new java.io.IOException(e);
        }
    }

    private static void envoyerListe(HttpExchange echange, List<Map<String, Object>> corps) throws java.io.IOException {
        byte[] octets = JSON.writeValueAsString(corps).getBytes(StandardCharsets.UTF_8);
        echange.getResponseHeaders().add("Content-Type", "application/json");
        echange.sendResponseHeaders(200, octets.length);
        echange.getResponseBody().write(octets);
    }

    private static void envoyer(HttpExchange echange, int statut, Map<String, Object> corps) throws java.io.IOException {
        byte[] octets = JSON.writeValueAsString(corps).getBytes(StandardCharsets.UTF_8);
        echange.getResponseHeaders().add("Content-Type", "application/json");
        echange.sendResponseHeaders(statut, octets.length);
        echange.getResponseBody().write(octets);
    }

    private static X509Certificate certificat(String nom, KeyPair cle, boolean serveur) throws Exception {
        Instant debut = Instant.now().minusSeconds(60);
        var b = new JcaX509v3CertificateBuilder(new X500Name(nom), BigInteger.valueOf(System.nanoTime()), java.util.Date.from(debut),
                java.util.Date.from(debut.plus(Duration.ofDays(1))), new X500Name(nom), cle.getPublic());
        if (serveur) {
            b.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(new GeneralName(GeneralName.dNSName, "localhost")));
        }
        return new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder("SHA256withECDSA").build(cle.getPrivate())));
    }

    private static Path magasin(Path fichier, String alias, KeyPair cle, X509Certificate certificat) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        if (cle == null) {
            ks.setCertificateEntry(alias, certificat);
        } else {
            ks.setKeyEntry(alias, cle.getPrivate(), MOT_DE_PASSE.toCharArray(), new Certificate[] {certificat});
        }
        try (FileOutputStream sortie = new FileOutputStream(fichier.toFile())) {
            ks.store(sortie, MOT_DE_PASSE.toCharArray());
        }
        return fichier;
    }

    private static KeyStore charger(Path fichier) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (var entree = java.nio.file.Files.newInputStream(fichier)) {
            ks.load(entree, MOT_DE_PASSE.toCharArray());
        }
        return ks;
    }
}
