package ca.vinaitsolution.vinasign.spike.icp;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.tsp.TimeStampRequestGenerator;
import org.bouncycastle.tsp.TimeStampResponse;

/**
 * Mesure de la TSA : (1) saturation à concurrence fixe, (2) débit imposé (50 requêtes/s, critère de VS-164). Chaque
 * réponse est analysée : statut accordé, nonce renvoyé, numéro de série jamais vu.
 */
final class Charge {

    private Charge() {}

    record Mesure(String nom, int requetes, int erreurs, double debit, double p50, double p95, double p99, double max,
                  boolean seriesUniques) {
        String json() {
            return String.format(java.util.Locale.ROOT,
                    "{\"mesure\":\"%s\",\"requetes\":%d,\"erreurs\":%d,\"debit_par_s\":%.1f,\"p50_ms\":%.1f,"
                            + "\"p95_ms\":%.1f,\"p99_ms\":%.1f,\"max_ms\":%.1f,\"series_uniques\":%b}",
                    nom, requetes, erreurs, debit, p50, p95, p99, max, seriesUniques);
        }
    }

    static void mesurer(URI tsa, Path sortie, int requetes, int concurrence, int debit, int secondes) throws Exception {
        HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .executor(Executors.newVirtualThreadPerTaskExecutor()).build();
        Set<BigInteger> series = ConcurrentHashMap.newKeySet();
        saturation(client, tsa, 300, concurrence, series, "echauffement");
        Mesure saturation = saturation(client, tsa, requetes, concurrence, series, "saturation-" + concurrence);
        Mesure imposee = debitImpose(client, tsa, debit, secondes, series);
        String json = "[" + saturation.json() + "," + imposee.json() + "]";
        Files.writeString(sortie.resolve("charge.json"), json);
        System.out.println(json);
    }

    private static Mesure saturation(HttpClient client, URI tsa, int n, int concurrence, Set<BigInteger> series,
                                     String nom) throws Exception {
        Semaphore permis = new Semaphore(concurrence);
        List<Double> durees = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger erreurs = new AtomicInteger();
        AtomicInteger doublons = new AtomicInteger();
        long debut = System.nanoTime();
        try (var executeur = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < n; i++) {
                permis.acquire();
                executeur.submit(() -> {
                    try {
                        appeler(client, tsa, durees, erreurs, doublons, series);
                    } finally {
                        permis.release();
                    }
                });
            }
        }
        double secondes = (System.nanoTime() - debut) / 1e9;
        return mesure(nom, n, durees, erreurs.get(), n / secondes, doublons.get() == 0);
    }

    private static Mesure debitImpose(HttpClient client, URI tsa, int parSeconde, int secondes, Set<BigInteger> series)
            throws Exception {
        List<Double> durees = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger erreurs = new AtomicInteger();
        AtomicInteger doublons = new AtomicInteger();
        int total = parSeconde * secondes;
        long intervalle = 1_000_000_000L / parSeconde;
        long debut = System.nanoTime();
        try (var executeur = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < total; i++) {
                long attente = debut + i * intervalle - System.nanoTime();
                if (attente > 0) {
                    Thread.sleep(attente / 1_000_000, (int) (attente % 1_000_000));
                }
                executeur.submit(() -> appeler(client, tsa, durees, erreurs, doublons, series));
            }
        }
        double duree = (System.nanoTime() - debut) / 1e9;
        return mesure("debit-" + parSeconde + "-par-s", total, durees, erreurs.get(), total / duree, doublons.get() == 0);
    }

    private static void appeler(HttpClient client, URI tsa, List<Double> durees, AtomicInteger erreurs,
                                AtomicInteger doublons, Set<BigInteger> series) {
        try {
            byte[] empreinte = new byte[32];
            new SecureRandom().nextBytes(empreinte);
            BigInteger nonce = new BigInteger(64, new SecureRandom());
            TimeStampRequestGenerator generateur = new TimeStampRequestGenerator();
            generateur.setCertReq(true);
            var requete = generateur.generate(NISTObjectIdentifiers.id_sha256, empreinte, nonce);
            long debut = System.nanoTime();
            HttpResponse<byte[]> reponse = client.send(HttpRequest.newBuilder(tsa)
                    .header("Content-Type", "application/timestamp-query")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(requete.getEncoded())).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            durees.add((System.nanoTime() - debut) / 1e6);
            TimeStampResponse jeton = new TimeStampResponse(reponse.body());
            jeton.validate(requete);
            if (!series.add(jeton.getTimeStampToken().getTimeStampInfo().getSerialNumber())) {
                doublons.incrementAndGet();
            }
        } catch (Exception e) {
            erreurs.incrementAndGet();
        }
    }

    private static Mesure mesure(String nom, int n, List<Double> durees, int erreurs, double debit, boolean uniques) {
        List<Double> triees = new ArrayList<>(durees);
        Collections.sort(triees);
        return new Mesure(nom, n, erreurs, debit, centile(triees, 50), centile(triees, 95), centile(triees, 99),
                triees.isEmpty() ? 0 : triees.get(triees.size() - 1), uniques);
    }

    private static double centile(List<Double> triees, int c) {
        return triees.isEmpty() ? 0 : triees.get(Math.min(triees.size() - 1, (int) Math.ceil(c / 100.0 * triees.size()) - 1));
    }
}
