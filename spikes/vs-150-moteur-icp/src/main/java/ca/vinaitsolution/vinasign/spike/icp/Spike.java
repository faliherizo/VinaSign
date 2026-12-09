package ca.vinaitsolution.vinasign.spike.icp;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Spike VS-150. Deux modes :
 * <ul>
 *   <li>{@code servir <pkcs11.cfg> <sortie> <port> <url-publique>} : génère la hiérarchie dans le HSM, écrit les
 *   certificats et CRL, puis sert /tsa, /ocsp, /crl/*, /ac/* et /sante ;</li>
 *   <li>{@code charge <url-tsa> <sortie> <requetes> <concurrence> <debit/s> <secondes>} : mesure de charge.</li>
 * </ul>
 * Le PIN vient de la variable SPIKE_PIN, jamais d'un argument (visible dans la liste des processus).
 */
public final class Spike {

    private Spike() {}

    public static void main(String[] arguments) throws Exception {
        switch (arguments[0]) {
            case "servir" -> servir(Path.of(arguments[1]), Path.of(arguments[2]), Integer.parseInt(arguments[3]), arguments[4]);
            case "charge" -> Charge.mesurer(URI.create(arguments[1]), Path.of(arguments[2]), Integer.parseInt(arguments[3]),
                    Integer.parseInt(arguments[4]), Integer.parseInt(arguments[5]), Integer.parseInt(arguments[6]));
            default -> throw new IllegalArgumentException("mode inconnu : " + arguments[0]);
        }
    }

    private static void servir(Path configuration, Path sortie, int port, String base) throws Exception {
        long debut = System.nanoTime();
        Hsm hsm = new Hsm(configuration, System.getenv("SPIKE_PIN").toCharArray());
        Hierarchie hierarchie = new Hierarchie(hsm, new Profils(base));
        hierarchie.ecrire(sortie);
        Tsa tsa = new Tsa(hierarchie);
        Ocsp ocsp = new Ocsp(hierarchie);

        HttpServer serveur = HttpServer.create(new InetSocketAddress(port), 256);
        serveur.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        serveur.createContext("/tsa", e -> poster(e, "application/timestamp-query", "application/timestamp-reply", tsa::repondre));
        serveur.createContext("/ocsp", e -> poster(e, "application/ocsp-request", "application/ocsp-response", ocsp::repondre));
        serveur.createContext("/crl/", e -> fichier(e, sortie, ".crl", "application/pkix-crl"));
        serveur.createContext("/ac/", e -> fichier(e, sortie, ".cer", "application/pkix-cert"));
        serveur.createContext("/sante", e -> envoyer(e, 200, "text/plain", "ok".getBytes()));
        // Essai seulement : simule l'écart d'horloge que chrony mesurerait.
        serveur.createContext("/essai/ecart", e -> {
            tsa.ecartMs.set(Long.parseLong(new String(lire(e.getRequestBody())).trim()));
            envoyer(e, 204, "text/plain", new byte[0]);
        });
        serveur.start();
        System.out.printf("pret en %d ms sur %d%n", (System.nanoTime() - debut) / 1_000_000, port);
    }

    interface Traitement { byte[] traiter(byte[] corps) throws Exception; }

    private static void poster(HttpExchange e, String typeAttendu, String typeReponse, Traitement traitement) throws IOException {
        try {
            if (!"POST".equals(e.getRequestMethod())) {
                envoyer(e, 405, "text/plain", new byte[0]);
            } else if (!typeAttendu.equals(e.getRequestHeaders().getFirst("Content-Type"))) {
                envoyer(e, 415, "text/plain", new byte[0]);
            } else {
                envoyer(e, 200, typeReponse, traitement.traiter(lire(e.getRequestBody())));
            }
        } catch (Exception erreur) {
            envoyer(e, 400, "text/plain", "requete invalide".getBytes());
        }
    }

    private static void fichier(HttpExchange e, Path dossier, String extension, String type) throws IOException {
        String nom = Path.of(e.getRequestURI().getPath()).getFileName().toString();
        if (!nom.matches("[a-z-]+\\" + extension)) {
            envoyer(e, 404, "text/plain", new byte[0]);
            return;
        }
        String base = nom.substring(0, nom.length() - extension.length());
        Path chemin = dossier.resolve(base + (extension.equals(".cer") ? ".pem" : ".crl"));
        if (!Files.exists(chemin)) {
            envoyer(e, 404, "text/plain", new byte[0]);
            return;
        }
        byte[] contenu = Files.readAllBytes(chemin);
        if (extension.equals(".cer")) {
            contenu = java.util.Base64.getMimeDecoder().decode(new String(contenu)
                    .replaceAll("-----[A-Z ]+-----", "").trim());
        }
        envoyer(e, 200, type, contenu);
    }

    private static byte[] lire(InputStream flux) throws IOException {
        try (flux) {
            return flux.readNBytes(1 << 20);
        }
    }

    private static void envoyer(HttpExchange e, int statut, String type, byte[] corps) throws IOException {
        e.getResponseHeaders().set("Content-Type", type);
        e.sendResponseHeaders(statut, corps.length == 0 ? -1 : corps.length);
        if (corps.length > 0) {
            try (var sortie = e.getResponseBody()) {
                sortie.write(corps);
            }
        }
        e.close();
    }
}
