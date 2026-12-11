package ca.vinaitsolution.vinasign.support;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HexFormat;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509v2CRLBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

/**
 * Connecteur public d'essai des services de confiance (VS-175) : empreintes de deux AC (la racine hors ligne, sans CRL
 * servie ; une AC en ligne avec sa CRL signée), inventaire des politiques. Une panne ou un service antérieur à
 * l'inventaire se simulent.
 */
public final class ServiceConfianceDEssai implements AutoCloseable {

    public static final String EMPREINTE_RACINE = "3a9f" + "0".repeat(56) + "0d7e";
    public static final String EMPREINTE_SIGNATURES = "b411" + "1".repeat(56) + "9ac3";
    public static final String PDF = "%PDF-1.7 politique d'essai";

    private final HttpServer serveur;
    private final byte[] crl;
    private final Instant prochaineMiseAJour;
    private volatile boolean enPanne;
    private volatile boolean sansInventaire;
    private volatile String empreintes;

    public ServiceConfianceDEssai() throws Exception {
        prochaineMiseAJour = Instant.now().plus(5, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS);
        crl = crl(prochaineMiseAJour);
        serveur = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        serveur.createContext("/", this::repondre);
        serveur.start();
    }

    public URI adresse() {
        return URI.create("http://127.0.0.1:" + serveur.getAddress().getPort());
    }

    public Instant prochaineMiseAJour() {
        return prochaineMiseAJour;
    }

    public int tailleCrl() {
        return crl.length;
    }

    public void panne(boolean panne) {
        this.enPanne = panne;
    }

    /** Service antérieur à l'inventaire des politiques : {@code GET /politiques} rend 404. */
    public void sansInventaire(boolean sans) {
        this.sansInventaire = sans;
    }

    /** Remplace la réponse de {@code GET /ac/empreintes} ; nulle : la réponse nominale. */
    public void empreintes(String json) {
        this.empreintes = json;
    }

    public static String empreintePdf() throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(PDF.getBytes(StandardCharsets.US_ASCII)));
    }

    private void repondre(HttpExchange ex) throws IOException {
        String chemin = ex.getRequestURI().getPath();
        try (ex) {
            if (enPanne) {
                ex.sendResponseHeaders(500, -1);
            } else if ("/ac/empreintes".equals(chemin) && empreintes != null) {
                json(ex, empreintes);
            } else if ("/ac/empreintes".equals(chemin)) {
                json(ex, """
                        [{"code":"racine","sujet":"CN=Racine VinaSign ESSAI,O=Vina IT Solution,C=CA","empreinteSha256":"%s",
                          "fin":"2046-12-18T00:00:00Z","taille":512},
                         {"code":"signatures","sujet":"CN=AC Signatures ESSAI,O=Vina IT Solution,C=CA","empreinteSha256":"%s",
                          "fin":"2036-12-18T00:00:00Z","taille":640}]""".formatted(EMPREINTE_RACINE, EMPREINTE_SIGNATURES));
            } else if ("/crl/signatures.crl".equals(chemin)) {
                ex.getResponseHeaders().add("Content-Type", "application/pkix-crl");
                ex.sendResponseHeaders(200, crl.length);
                ex.getResponseBody().write(crl);
            } else if ("/politiques".equals(chemin) && !sansInventaire) {
                json(ex, """
                        [{"code":"pc-icp-vina","version":"1.0","date":"2027-05-28","empreinteSha256":"%s","taille":%d},
                         {"code":"ph-vinasign-time","version":null,"date":null,"empreinteSha256":"%s","taille":%d}]"""
                        .formatted(empreintePdf(), PDF.length(), empreintePdf(), PDF.length()));
            } else {
                ex.sendResponseHeaders(404, -1);
            }
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private static void json(HttpExchange ex, String corps) throws IOException {
        byte[] octets = corps.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(200, octets.length);
        ex.getResponseBody().write(octets);
    }

    private static byte[] crl(Instant prochaine) throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        KeyPair cle = g.generateKeyPair();
        X509v2CRLBuilder b = new X509v2CRLBuilder(new X500Name("CN=AC Signatures ESSAI"), new Date());
        b.setNextUpdate(Date.from(prochaine));
        return b.build(new JcaContentSignerBuilder("SHA256withECDSA").build(cle.getPrivate())).getEncoded();
    }

    @Override
    public void close() {
        serveur.stop(0);
    }
}
